package dev.qdhshamiro.livemods.engine.library;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import net.fabricmc.loader.api.FabricLoader;

import dev.qdhshamiro.livemods.engine.change.Change.Kind;
import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.library.Installer.Arrival;
import dev.qdhshamiro.livemods.engine.library.Installer.Report;
import dev.qdhshamiro.livemods.engine.library.Installer.Wanted;
import dev.qdhshamiro.livemods.engine.library.Library.Item;
import dev.qdhshamiro.livemods.engine.library.Library.Place;
import dev.qdhshamiro.livemods.engine.source.Project;
import dev.qdhshamiro.livemods.engine.source.Release;
import dev.qdhshamiro.livemods.engine.source.Release.Channel;
import dev.qdhshamiro.livemods.engine.source.Release.Need;
import dev.qdhshamiro.livemods.engine.source.Search;
import dev.qdhshamiro.livemods.engine.source.Source;

/** Every test brings mods with other names, because they stay in this Java. */
class InstallerTest {
	/** Knows a few releases and nothing else. */
	private static final class Shop implements Source {
		private final Map<String, Release> releases = new HashMap<>();
		private final Map<String, byte[]> files = new HashMap<>();

		Release put(String project, byte[] jar, String... needs) {
			Release release = new Release(name(), project, dev.qdhshamiro.livemods.engine.source.Kind.MOD, "1", Channel.RELEASE, Instant.EPOCH, project + ".jar", null, null, 0,
					Map.of(), Stream.of(needs).map(need -> new Need(need, null)).toList());
			releases.put(project, release);
			files.put(project, jar);
			return release;
		}

		@Override
		public Map<String, Release> identify(java.util.Collection<String> hashes) {
			Map<String, Release> known = new HashMap<>();
			for (String hash : hashes) if (releases.containsKey(hash)) known.put(hash, releases.get(hash));
			return known;
		}

		Path get(Release release, Path folder) throws IOException {
			return Files.write(Files.createDirectories(folder).resolve(release.file()), files.get(release.project()));
		}

		@Override
		public String name() {
			return "Shop";
		}

		@Override
		public Project.Page search(Search search) {
			throw new UnsupportedOperationException();
		}

		@Override
		public Optional<Project> open(String link) {
			throw new UnsupportedOperationException();
		}

		@Override
		public List<Release> releases(Project project, String game) {
			throw new UnsupportedOperationException();
		}

		@Override
		public Optional<Release> release(Need need, String game) {
			return Optional.ofNullable(releases.get(need.project()));
		}

		@Override
		public Optional<Release> named(String mod, String game) {
			return Optional.ofNullable(releases.get(mod));
		}
	}

	@TempDir(cleanup = CleanupMode.NEVER)
	Path temp;
	private Path mods;
	private Changes changes;
	private Library library;
	private Installer installer;
	private final Shop shop = new Shop();

	@BeforeEach
	void folders() throws IOException {
		Path game = temp.toAbsolutePath().normalize();
		mods = Files.createDirectories(game.resolve("mods"));
		changes = new Changes(game);
		library = new Library(game);
		installer = new Installer(game, "1", library, changes, shop::get, Runnable::run, Runnable::run, () -> false);
	}

	private static byte[] mod(String id, String version, String more) throws IOException {
		java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(bytes)) {
			ZipEntry entry = new ZipEntry("fabric.mod.json");
			entry.setTime(0);
			out.putNextEntry(entry);
			out.write(("{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"" + version + "\"" + more + "}").getBytes(StandardCharsets.UTF_8));
			ZipEntry icon = new ZipEntry("icon.png");
			icon.setTime(0);
			out.putNextEntry(icon);
			out.write(new byte[] {1, 2, 3});
		}
		return bytes.toByteArray();
	}

	private static String needs(String... mods) {
		return ", \"depends\": {" + String.join(", ", Stream.of(mods).map(mod -> "\"" + mod + "\": \"*\"").toList()) + "}";
	}

	private Item item(String id) throws IOException {
		return library.scan().stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
	}

	private List<String> files() throws IOException {
		try (Stream<Path> files = Files.list(mods)) {
			return files.map(file -> file.getFileName().toString()).sorted().toList();
		}
	}

	private static String problem(CompletableFuture<Report> report) {
		return Installer.reason(assertThrows(CompletionException.class, report::join));
	}

	@Test
	void bringsAModWithWhatItNeeds() throws IOException {
		shop.put("lib", mod("i-lib", "1", ""));
		shop.put("known", mod("mod-a", "1", ""));
		Release wanted = shop.put("main", mod("i-main", "1", needs("i-lib", "mod-a")), "lib", "known");
		Report report = installer.install(shop, wanted).join();
		assertNull(report.later());
		assertTrue(Gates.isOn("i-main") && Gates.isOn("i-lib"));
		assertEquals(List.of("lib.jar", "main.jar"), files());
		assertEquals(Place.LOADED, item("i-main").place());
		assertEquals("", installer.step());
		try (Stream<Path> rest = Files.list(temp.resolve("livemods/downloads"))) {
			assertEquals(0, rest.count());
		}
		changes.undo();
		assertEquals(2, changes.movesAtExit().size());
		assertFalse(Gates.isOn("i-main"));
	}

	private static String isFor(String game) {
		return ", \"depends\": {\"minecraft\": \"" + game + "\"}";
	}

	private Path elsewhere(String name, byte[] jar) throws IOException {
		return Files.write(Files.createDirectories(temp.resolve("elsewhere")).resolve(name), jar);
	}

	@Test
	void aProfileBringsWhatIsMissing() throws IOException {
		shop.put("g-hash", mod("g-known", "1", ""));
		shop.put("g-named", mod("g-named", "1", needs("g-need")));
		shop.put("g-need", mod("g-need", "1", ""));
		shop.put("g-other", mod("g-wrong", "1", ""));
		Path file = elsewhere("file.jar", mod("g-file", "1", ""));
		Arrival arrival = installer.gather(shop, List.of(new Wanted("g-file", "x", file), new Wanted("g-known", "g-hash", null), new Wanted("g-named", null, null), new Wanted("g-other", null, null),
				new Wanted("g-nowhere", "y", temp.resolve("gone.jar")))).join();
		for (String mod : List.of("g-file", "g-known", "g-named", "g-need")) assertTrue(Gates.isOn(mod), mod);
		assertEquals(1, arrival.reports().size(), "all of them joined together");
		assertEquals(2, arrival.problems().size(), arrival.problems().toString());
		assertEquals(List.of("file.jar", "g-hash.jar", "g-named.jar", "g-need.jar"), files());
		assertTrue(Files.exists(file), "the other launcher keeps its file");
		try (Stream<Path> rest = Files.list(temp.resolve("livemods/downloads"))) {
			assertEquals(0, rest.count());
		}
	}

	@Test
	void whatCannotJoinDoesNotStopTheOthers() throws IOException {
		Path early = elsewhere("early.jar", mod("h-early", "1", ", \"depends\": {\"h-lib\": \"*\"}, \"entrypoints\": {\"preLaunch\": [\"gg.essential.loader.stage0.EssentialSetupPreLaunch\"]}"));
		Path lib = elsewhere("lib.jar", mod("h-lib", "1", ""));
		Path good = elsewhere("good.jar", mod("h-good", "1", ""));
		Path lonely = elsewhere("lonely.jar", mod("h-lonely", "1", needs("h-nowhere")));
		Arrival arrival = installer.gather(shop, List.of(new Wanted("h-early", null, early), new Wanted("h-lib", null, lib), new Wanted("h-lonely", null, lonely), new Wanted("h-good", null, good))).join();
		assertTrue(Gates.isOn("h-lib") && Gates.isOn("h-good"));
		assertEquals(1, arrival.reports().stream().filter(report -> report.later() != null).count());
		assertEquals(1, arrival.problems().size(), arrival.problems().toString());
		assertTrue(arrival.problems().get(0).contains("h-nowhere"), arrival.problems().toString());
		assertEquals(List.of("early.jar", "good.jar", "lib.jar"), files());
	}

	@Test
	void aJarForAnotherMinecraftIsReplaced() throws IOException {
		Path old = elsewhere("old.jar", mod("j-old", "1", isFor("0.5")));
		shop.put("j-old", mod("j-old", "2", ""));
		assertEquals(List.of(), installer.gather(shop, List.of(new Wanted("j-old", "z", old))).join().problems());
		assertEquals("2", FabricLoader.getInstance().getModContainer("j-old").orElseThrow().getMetadata().getVersion().getFriendlyString());
	}

	@Test
	void findsWhatTheAuthorDidNotList() throws IOException {
		shop.put("i-unlisted", mod("i-unlisted", "1", needs("i-deeper")));
		shop.put("i-deeper", mod("i-deeper", "1", ""));
		Release wanted = shop.put("quiet", mod("i-quiet", "1", needs("i-unlisted")));
		assertNull(installer.install(shop, wanted).join().later());
		assertTrue(Gates.isOn("i-quiet") && Gates.isOn("i-unlisted") && Gates.isOn("i-deeper"));
		assertEquals(List.of("i-deeper.jar", "i-unlisted.jar", "quiet.jar"), files());
	}

	@Test
	void takesNoStrangerThatOnlyHasTheName() throws IOException {
		shop.put("i-wanted", mod("i-stranger", "1", ""));
		Release wanted = shop.put("fooled", mod("i-fooled", "1", needs("i-wanted")));
		assertTrue(problem(installer.install(shop, wanted)).contains("i-wanted"));
		assertEquals(List.of(), files());
	}

	@Test
	void leavesNothingBehindIfItCannotRun() throws IOException {
		Files.write(mods.resolve("old.jar.disabled"), mod("i-lonely", "0", ""));
		Release wanted = shop.put("lonely", mod("i-lonely", "1", needs("i-nowhere")), "nowhere");
		assertTrue(problem(installer.install(shop, wanted)).contains("i-nowhere"));
		assertEquals(List.of("old.jar.disabled"), files());
		assertTrue(changes.last().isEmpty());
	}

	@Test
	void whatNeedsARestartStays() throws IOException {
		Release wanted = shop.put("early", mod("i-early", "1", ", \"entrypoints\": {\"preLaunch\": [\"gg.essential.loader.stage0.EssentialSetupPreLaunch\"]}"));
		Report report = installer.install(shop, wanted).join();
		assertTrue(report.later().contains("before the game starts"), report.later());
		assertEquals(List.of("early.jar"), files());
		assertEquals(Place.WAITING, item("i-early").place());
		assertEquals(Kind.ADD, changes.last().orElseThrow().kind());
		changes.undo();
		assertTrue(changes.isLeaving(mods.resolve("early.jar")));
	}

	private static String running(String id) {
		return FabricLoader.getInstance().getModContainer(id).orElseThrow().getMetadata().getVersion().getFriendlyString();
	}

	@Test
	void anotherVersionTakesItsPlaceAtOnce() throws IOException {
		installer.install(shop, shop.put("swap", mod("i-swap", "1", ""))).join();
		Report report = installer.install(shop, shop.put("swap", mod("i-swap", "2", ""))).join();
		assertNull(report.later());
		assertEquals("2", running("i-swap"));
		assertTrue(Gates.isOn("i-swap"));
		assertEquals(List.of("2-swap.jar", "swap.jar"), files());
		assertEquals(Map.of(mods.resolve("swap.jar"), temp.toAbsolutePath().normalize().resolve("livemods/removed/swap.jar")), changes.movesAtExit());
		assertEquals(Kind.UPDATE, changes.last().orElseThrow().kind());

		assertEquals(List.of(), changes.undo().orElseThrow().missing());
		assertEquals("1", running("i-swap"));
		assertEquals(Map.of(mods.resolve("2-swap.jar"), temp.toAbsolutePath().normalize().resolve("livemods/removed/2-swap.jar")), changes.movesAtExit());
	}

	@Test
	void aNewerVersionWaitsForTheRestart() throws IOException {
		installer.install(shop, shop.put("grow", mod("i-grow", "1", ""))).join();
		assertTrue(problem(installer.install(shop, shop.put("grow", mod("i-grow", "1", "")))).contains("running already"));
		Report report = installer.install(shop, shop.put("grow", mod("i-grow", "2", needs("i-new-need")), "new-need")).join();
		assertEquals("Version 2 takes the place of 1", report.later());
		Path fresh = temp.toAbsolutePath().normalize().resolve("livemods/downloads/grow.jar");
		assertEquals(Map.of(mods.resolve("grow.jar"), temp.toAbsolutePath().normalize().resolve("livemods/removed/grow.jar"), fresh, mods.resolve("grow.jar")), changes.movesAtExit());
		installer.clean();
		assertTrue(Files.exists(fresh));
		assertTrue(problem(installer.install(shop, shop.put("grow", mod("i-grow", "3", "")))).contains("changes already"));
		changes.undo();
		assertEquals(Map.of(), changes.movesAtExit());
		installer.clean();
		assertFalse(Files.exists(fresh));
	}

	@Test
	void storedModsWakeUpTogether() throws IOException {
		Files.write(mods.resolve("s.jar.disabled"), mod("i-sleeper", "1", needs("i-pillow")));
		Files.write(mods.resolve("p.jar.disabled"), mod("i-pillow", "1", ""));
		assertEquals(Place.STORED, item("i-sleeper").place());
		assertNull(installer.wake(mods.resolve("s.jar.disabled")).join().later());
		assertEquals(List.of("p.jar", "s.jar"), files());
		changes.undo();
		assertEquals(Map.of(mods.resolve("s.jar"), mods.resolve("s.jar.disabled"), mods.resolve("p.jar"), mods.resolve("p.jar.disabled")), changes.movesAtExit());
	}

	@Test
	void aFreshVersionReplacesTheStoredOne() throws IOException {
		Files.write(mods.resolve("t.jar.disabled"), mod("i-twin", "1", ""));
		installer.install(shop, shop.put("t", mod("i-twin", "2", ""))).join();
		assertEquals(List.of("t.jar"), files());
		assertEquals("2", item("i-twin").about().version());
		changes.undo();
		assertEquals(mods.resolve("t.jar.disabled"), changes.movesAtExit().get(temp.toAbsolutePath().normalize().resolve("livemods/removed/t.jar.disabled")));
	}

	@Test
	void jarsOfThePlayerAreSafe() throws IOException {
		Path own = Files.write(temp.resolve("own.jar"), mod("i-own", "1", needs("i-nowhere")));
		assertTrue(problem(installer.copy(own)).contains("i-nowhere"));
		assertTrue(Files.exists(own));
		assertEquals(List.of(), files());
		Path there = Files.copy(own, mods.resolve("own.jar"));
		assertTrue(problem(installer.join(there)).contains("i-nowhere"));
		assertTrue(Files.exists(there));
		Path text = Files.writeString(temp.resolve("text.jar"), "hello");
		assertEquals("text.jar is damaged", problem(installer.copy(text)));
	}

	@Test
	void aModThatCrashedBeforeTakesTheSafeWay() throws IOException {
		Path game = temp.toAbsolutePath().normalize();
		Path jar = Files.write(mods.resolve("boom.jar"), mod("i-boom", "1", ", \"name\": \"Boom\""));
		Files.createDirectories(game.resolve("livemods"));
		Files.writeString(game.resolve("livemods/rescue.txt"), "crashed\ni-boom\t1\tBoom\t" + dev.qdhshamiro.livemods.engine.restart.Rescue.hash(jar) + "\n");
		assertEquals(Optional.of("Boom crashed the game, so it is off again."), installer.afterRescue());
		assertEquals(Optional.empty(), installer.afterRescue(), "told twice");

		Report report = installer.join(jar).join();
		assertEquals("It crashed the game before", report.later());
		assertEquals(jar, report.retry());
		assertEquals(Place.WAITING, item("i-boom").place());

		assertNull(installer.tryLive(report.retry()).join().later());
		assertTrue(Gates.isOn("i-boom"));
	}

	@Test
	void listsWhatIsThere() throws IOException {
		Files.write(mods.resolve("w.jar"), mod("i-waiting", "3", """
				, "name": "Waiting Mod", "description": "two
				lines", "authors": ["A", {"name": "B"}], "contact": {"homepage": "https://example.net"}, "icon": {"16": "small.png", "64": "./icon.png"}"""));
		Item item = item("i-waiting");
		assertEquals(Place.WAITING, item.place());
		assertEquals("Waiting Mod", item.about().name());
		assertEquals(List.of("A", "B"), item.about().authors());
		assertEquals(Map.of("homepage", "https://example.net"), item.about().links());
		assertArrayEquals(new byte[] {1, 2, 3}, library.icon(item).orElseThrow());

		Path half = Files.writeString(mods.resolve("half.jar"), "half");
		assertEquals(1, library.scan().stream().filter(one -> one.place() == Place.WAITING).count(), "still being copied");
		Files.setLastModifiedTime(half, java.nio.file.attribute.FileTime.from(Instant.now().minusSeconds(60)));
		assertEquals("half.jar is damaged", item("half.jar").problem());
		Set<String> loaded = Set.copyOf(library.scan().stream().filter(one -> one.place() == Place.LOADED).map(Item::id).toList());
		assertTrue(loaded.containsAll(Set.of("mod-a", "livemods-engine")) && !loaded.contains("java"), loaded.toString());
	}
}
