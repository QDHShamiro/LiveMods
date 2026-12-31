package dev.qdhshamiro.livemods.engine.load;

import mod.busy.Busy;
import mod.first.First;
import mod.l.Host;
import mod.l.Visitor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.Boost;
import dev.qdhshamiro.livemods.engine.boost.LateObjects;
import dev.qdhshamiro.livemods.engine.boost.MissedBoot;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import mini.game.Attic;
import mini.game.Cellar;
import mini.game.Chest;
import mini.game.Crate;
import mini.game.Game;
import mini.game.Kettle;
import mini.game.Crown;
import mini.game.Depot;
import mini.game.Larder;
import mini.game.Pantry;
import mini.game.Buffet;
import mini.game.Gong;
import mini.game.Porch;
import mini.game.Room;
import mini.game.Safe;
import mini.game.Spoons;
import mod.e.ModE;
import mod.f.Shelf;
import mod.carrier.Carrier;
import mod.g.ModG;
import mod.late.Late;
import mod.porter.Porter;
import mod.runner.Runner;
import mod.user.User;
import mod.m.ModM;
import mod.open.Robber;
import mod.self.Self;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.impl.renderer.RendererManager;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/** Real jars join the running mini game, first without Boost and then with it. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LiveLoaderTest {
	private static final Path CLASSES = Path.of(System.getProperty("mini.live"));
	private static final String LAMP = " and a lamp";

	@TempDir(cleanup = CleanupMode.NEVER)
	static Path game;
	private static LiveLoader loader;
	private static Room old;
	private static Chest chest;

	@BeforeAll
	static void gameRuns() {
		assertNull(LiveEngine.problem());
		loader = new LiveLoader(game);
		old = new Room(4);
		new Safe().vault();
		new Cellar();
		chest = new Chest();
		assertEquals("crate", Crate.kind());
		Game.main(new String[0]);
		ClassInfo.forName("mini/game/Attic"); // Mixin reads many classes long before the game needs them
	}

	private static String about(String id, String more) {
		return "{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"1.0.0\"" + (more.isEmpty() ? "" : ", " + more) + "}";
	}

	private static String mixins(String type, String name) {
		return "{\"required\": true, \"package\": \"" + type + "\", \"compatibilityLevel\": \"JAVA_17\", \"mixins\": [\"" + name + "\"]}";
	}

	private static byte[] text(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	/** @param classes a folder with classes, or null */
	private static Path jar(String name, String classes, Map<String, byte[]> files) throws IOException {
		Path jar = Files.createDirectories(game.resolve("mods")).resolve(name + ".jar");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			Map<String, byte[]> all = new TreeMap<>(files);
			if (classes != null) {
				try (Stream<Path> found = Files.walk(CLASSES.resolve(classes))) {
					for (Path file : found.filter(Files::isRegularFile).toList()) all.put(CLASSES.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
				}
			}
			for (Map.Entry<String, byte[]> file : all.entrySet()) {
				ZipEntry entry = new ZipEntry(file.getKey());
				entry.setTime(0); // the same mod is the same file every time
				out.putNextEntry(entry);
				out.write(file.getValue());
			}
		}
		return jar;
	}

	private static Path jar(String id, String classes, String more) throws IOException {
		return jar(id, classes, Map.of("fabric.mod.json", text(about(id, more))));
	}

	private static Path withTweaks(String id, String classes, String tweaks) throws IOException {
		return jar(id, classes, Map.of("fabric.mod.json", text(about(id, "\"accessWidener\": \"some.accesswidener\"")), "some.accesswidener", text(tweaks)));
	}

	private static Path modE() throws IOException {
		Path inner = jar("inner", "mod/f", Map.of("fabric.mod.json", text(about("mod-f", """
				"entrypoints": {"main": ["mod.f.Shelf"]}, "languageAdapters": {"loud": "mod.f.Loud"}"""))));
		byte[] library = Files.readAllBytes(inner);
		Files.delete(inner);
		return jar("mod-e", "mod/e", Map.of(
				"META-INF/jars/f.jar", library,
				"mod-e.mixins.json", text(mixins("mod.e.mixin", "RoomMixin")),
				"mod-e.accesswidener", text("""
						accessWidener v2 official
						accessible field mini/game/Room size I
						accessible method mini/game/Room clean (Ljava/lang/String;)Ljava/lang/String;
						accessible method mini/game/Room <init> (Ljava/lang/String;)V
						"""),
				"fabric.mod.json", text(about("mod-e", """
						"entrypoints": {"preLaunch": ["mod.e.ModE::early"], "main": ["mod.e.ModE"], "client": [{"adapter": "loud", "value": "mod.e.ClientE"}]},
						"mixins": ["mod-e.mixins.json"], "accessWidener": "mod-e.accesswidener",
						"depends": {"mod-a": "*", "mod-f": ">=1.0.0", "minigame": "1.0.0"}, "jars": [{"file": "META-INF/jars/f.jar"}]"""))));
	}

	private static Joined bring(Path... jars) throws NotLiveException {
		return loader.join(loader.look(List.of(jars)));
	}

	private static NotLiveException refuse(Path... jars) {
		List<ModContainer> before = List.copyOf(FabricLoader.getInstance().getAllMods());
		NotLiveException problem = assertThrows(NotLiveException.class, () -> bring(jars));
		System.out.println("INFO " + jars[0].getFileName() + ": " + problem.getMessage() + (problem.getCause() == null ? "" : " <- " + problem.getCause()));
		assertEquals(before, List.copyOf(FabricLoader.getInstance().getAllMods()));
		assertEquals("room", old.describe());
		return problem;
	}

	static List<Arguments> refused() {
		return List.of(
				arguments("needs", "\"depends\": {\"mod-z\": \"*\"}", "mod-z"),
				arguments("breaks", "\"breaks\": {\"mod-a\": \"*\"}", "mod-a"),
				arguments("early", "\"entrypoints\": {\"preLaunch\": [\"gg.essential.loader.stage0.EssentialSetupPreLaunch\"]}", "before the game starts"),
				arguments("server", "\"environment\": \"server\"", "only for servers"),
				arguments("mod-a", "", "running already"),
				arguments("fabric-events-v9", "", "from the start"),
				arguments("language", "\"entrypoints\": {\"main\": [{\"adapter\": \"kotlin\", \"value\": \"some.Type\"}]}", "language kotlin"),
				arguments("mixins", "\"mixins\": [\"missing.mixins.json\"]", "mixins"),
				arguments("widener", "\"accessWidener\": \"missing.accesswidener\"", "missing.accesswidener"),
				arguments("provides", "\"provides\": [\"mod-a\"]", "replaces mod-a"));
	}

	@Order(1)
	@ParameterizedTest(name = "{0}")
	@MethodSource("refused")
	void saysNoToWhatDoesNotFit(String id, String more, String reason) throws IOException {
		assertTrue(refuse(jar(id, null, more)).getMessage().contains(reason));
	}

	static List<Arguments> accepted() {
		return List.of(
				arguments("notifier", "\"entrypoints\": {\"preLaunch\": [\"me.shedaniel.errornotifier.fabric.ErrorNotifierFabric\"]}"),
				arguments("fabric-permissions-api-v0", ""));
	}

	@Order(1)
	@ParameterizedTest(name = "{0}")
	@MethodSource("accepted")
	void takesWhatOnlyLooksLikeAPartOfTheStart(String id, String more) throws Exception {
		assertEquals(List.of(), bring(jar(id, null, more)).problems());
		assertTrue(FabricLoader.getInstance().isModLoaded(id));
		assertTrue(SwitchBoard.hasSwitch(id));
	}

	static List<Arguments> tooClosed() {
		return List.of(
				arguments("mark", "extendable method mini/game/Crate mark ()Ljava/lang/String;", "mark"),
				arguments(null, "inject-interface mini/game/Room mini/game/Named", "Named"),
				arguments(null, "extend-enum mini/game/Room NEW", "Room"));
	}

	private static void checkTooClosed(String classes, String line, String reason) throws IOException {
		boolean isNew = line.startsWith("inject") || line.startsWith("extend-");
		Path jar = withTweaks("closed-" + reason.toLowerCase(), classes == null ? null : "mod/no/" + classes, (isNew ? "classTweaker v2 official\n" : "accessWidener v2 official\n") + line + "\n");
		assertTrue(refuse(jar).getMessage().contains(reason));
	}

	@Order(1)
	@ParameterizedTest(name = "{1}")
	@MethodSource("tooClosed")
	void saysNoToWhatStaysClosed(String classes, String line, String reason) throws IOException {
		checkTooClosed(classes, line, reason);
	}

	@Test
	@Order(1)
	void saysNoToOtherFiles() throws IOException {
		assertTrue(refuse(jar("other", null, Map.of("plugin.yml", text("name: Other")))).getMessage().contains("not a Fabric mod"));
		assertTrue(refuse(jar("broken", null, Map.of("fabric.mod.json", text("{")))).getMessage().contains("damaged"));
		assertTrue(refuse(Files.writeString(game.resolve("mods/text.jar"), "no jar")).getMessage().contains("damaged"));
		assertTrue(refuse(game.resolve("mods/missing.jar")).getMessage().contains("read"));
		assertTrue(refuse(withTweaks("names", null, "accessWidener v2 intermediary\n")).getMessage().contains("this version of the game"));
	}

	@Test
	@Order(2)
	void joinsWithoutBoost() throws Exception {
		Path jar = jar("mod-g", "mod/g", Map.of(
				"mod-g.mixins.json", text(mixins("mod.g.mixin", "AtticMixin")),
				"g.accesswidener", text("""
						accessWidener v2 official
						accessible field mini/game/Attic boxes I
						accessible method mini/game/Attic dust (I)Ljava/lang/String;
						"""),
				"fabric.mod.json", text(about("mod-g", """
						"entrypoints": {"main": ["mod.g.ModG"]}, "mixins": ["mod-g.mixins.json"], "accessWidener": "g.accesswidener\""""))));
		NewMods found = loader.look(List.of(jar));
		assertEquals(Set.of("mod-g"), found.ids());
		assertFalse(FabricLoader.getInstance().isModLoaded("mod-g"));

		Joined joined = loader.join(found);
		assertEquals(List.of(), joined.problems());
		assertEquals(Set.of("mod-g"), joined.on());
		assertEquals("attic with 7", ModG.atStartForOthers, "for everybody else its mixins wait until it is ready");
		assertEquals("attic with 7" + LAMP, ModG.atStart, "it has them itself, like in a normal start");
		assertEquals("attic with 7" + LAMP, new Attic().describe());
		assertEquals("dust7", ModG.peek(new Attic()));
		assertEquals(List.of("g"), ModG.heard());

		SwitchBoard.set("mod-g", false);
		assertEquals("attic with 7", new Attic().describe());
		assertEquals(List.of(), ModG.heard());
		SwitchBoard.set("mod-g", true);
		assertEquals("attic with 7" + LAMP, new Attic().describe());
		assertEquals(List.of("g"), ModG.heard());

		ModContainer mod = FabricLoader.getInstance().getModContainer("mod-g").orElseThrow();
		assertEquals(List.of(jar.toAbsolutePath().normalize()), mod.getOrigin().getPaths());
		assertTrue(mod.findPath("fabric.mod.json").isPresent());
		assertTrue(refuse(jar).getMessage().contains("running already"));
		Files.delete(jar);
	}

	/** Java has these classes for a long time. It works because they were open from the start. */
	@Test
	@Order(2)
	void buildsOnWhatTheGameKeepsForItself() throws Exception {
		assertEquals("one lock, 10 kg", new Safe().locks());
		Path jar = withTweaks("mod-open", "mod/open", """
				accessWidener v2 official
				extendable class mini/game/Safe
				accessible method mini/game/Safe <init> (I)V
				extendable method mini/game/Safe weight ()I
				extendable method mini/game/Safe method_7 ()Ljava/lang/String;
				accessible class mini/game/Vault
				""");
		assertEquals(Set.of("mod-open"), bring(jar).on());
		assertEquals(9, Robber.size());
		assertEquals(6, Robber.rob());
		assertEquals("two locks, 500 kg", Robber.locks());
		assertEquals("one lock, 10 kg", new Safe().locks());
	}

	@Test
	@Order(3)
	void joinsTogether() throws Exception {
		Path user = jar("mod-i", null, "\"depends\": {\"mod-j\": \"*\"}");
		assertTrue(refuse(user).getMessage().contains("mod-j"));
		List<String> seen = new ArrayList<>();
		SwitchBoard.add(new SwitchBoard.Part() {
			@Override
			public String name() {
				return "seen";
			}

			@Override
			public void joined(BitSet gates) {
				seen.add("joined " + names(gates) + (Gates.isOn("mod-i") || Gates.isOn("mod-j") ? " on" : " off"));
			}

			@Override
			public void after(BitSet gates, boolean on) {
				seen.add((on ? "on " : "off ") + names(gates));
			}
		});
		assertEquals(Set.of("mod-i", "mod-j"), bring(user, jar("mod-j", null, "")).on());
		assertEquals(List.of("joined [mod-i, mod-j] off", "on [mod-i, mod-j]"), seen);
	}

	/** Nobody can know about them before the mod has started. */
	@Test
	@Order(7)
	void takesMixinsThatTheModRegistersItself() throws Exception {
		Path jar = jar("mod-p", "mod/p", Map.of("mod-p.mixins.json", text(mixins("mod.p.mixin", "CellarMixin")),
				"fabric.mod.json", text(about("mod-p", "\"entrypoints\": {\"preLaunch\": [\"mod.p.Early\"]}"))));
		Cellar cellar = new Cellar();
		String plain = cellar.describe();
		assertEquals(List.of(), bring(jar).problems());
		assertEquals("painted " + plain, cellar.describe());
		SwitchBoard.set("mod-p", false);
		assertEquals(plain, cellar.describe());
	}

	/** The game fills its lists long before, and the mod is still off while it starts. */
	@Test
	@Order(7)
	void hooksInTheStartOfTheGameRunBeforeTheMod() throws Exception {
		MissedBoot.know(Depot.class);
		MissedBoot.knowLists(Larder.class);
		ArrayList<String> spoons = new ArrayList<>(List.of("tea"));
		MissedBoot.knowList(Spoons.class, spoons);
		LateObjects.knowLast(Buffet.class);
		Depot.start();
		assertEquals(List.of("soup"), Buffet.DISHES);
		assertEquals(List.of("jam"), Larder.JARS);
		assertEquals("none", Crown.WORN.label());
		assertEquals("none", Pantry.seal());
		Path jar = jar("mod-t", "mod/t", Map.of("mod-t.mixins.json", text(mixins("mod.t.mixin", "NamedMixin\", \"PlatformMixin\", \"RackMixin\", \"JarsMixin\", \"SpoonsMixin\", \"BuffetMixin\", \"PantryMixin")),
				"fabric.mod.json", text(about("mod-t", "\"entrypoints\": {\"main\": [\"mod.t.ModT\"]}, \"mixins\": [\"mod-t.mixins.json\"]"))));
		assertEquals(List.of(), bring(jar).problems());
		assertEquals(List.of("saw", "drill", "fabric", "gold"), Depot.TOOLS);
		assertEquals(Set.of("jam", "honey", "pickles"), Set.copyOf(Larder.JARS));
		assertEquals(3, Larder.JARS.size(), "the game does not fill it again");
		assertEquals(List.of("tea", "soup"), spoons, "a list that only the test knows");
		assertEquals(List.of("soup", "cake"), Buffet.DISHES, "the class starts after the mod");
		assertEquals("wax", Pantry.seal(), "the field gets its value after the mod has started");
	}

	/** The library has started long ago, and only then it starts the mods that use it. */
	@Test
	@Order(3)
	void aLibraryStartsWhoComesLater() throws Exception {
		String uses = "\"depends\": {\"mod-l\": \"*\"}, \"entrypoints\": {\"main\": [\"mod.l.Visitor\"], \"mod-l\": [\"mod.l.Visitor\"]}";
		assertEquals(List.of(), bring(jar("mod-l", "mod/l", "\"entrypoints\": {\"main\": [\"mod.l.ModL\"]}")).problems());
		assertEquals(List.of(), bring(jar("mod-v", null, uses)).problems());
		assertEquals(List.of("arrived", "started"), Visitor.STEPS);
		assertEquals(List.of(), bring(jar("mod-w", null, uses.replace("\"main\": [\"mod.l.Visitor\"], ", ""))).problems());
		assertEquals(List.of("arrived", "started", "arrived"), Visitor.STEPS, "the first one is not started again");
	}

	/** It goes through the mods by itself and does something with them afterwards. */
	@Test
	@Order(4)
	void aLibraryLoopsOverWhoComesLater() throws Throwable {
		Visitor.STEPS.clear();
		assertEquals(List.of(), bring(jar("mod-host", "mod/l", "\"entrypoints\": {\"main\": [\"mod.l.Host\"]}")).problems());
		assertEquals(List.of("opened", "washed cups"), Visitor.STEPS);
		Visitor.STEPS.clear();
		assertEquals(List.of(), bring(jar("mod-heard", null, "\"depends\": {\"mod-host\": \"*\"}, \"entrypoints\": {\"mod-host\": [\"mod.l.Visitor\"]}")).problems());
		assertEquals(List.of("mod-heard", "arrived"), Visitor.STEPS);
		LibraryRest.of(Host.class, "onInitialize").invokeExact();
		assertEquals(List.of("mod-heard", "arrived", "washed cups"), Visitor.STEPS);
		assertThrows(NoSuchMethodException.class, () -> LibraryRest.of(Visitor.class, "onInitialize"));
	}

	/** Some look whether their hooks are there, others register something that only works with them. */
	@Test
	@Order(3)
	void itsHooksWorkWhenItStarts() throws Exception {
		String uses = "\"entrypoints\": {\"main\": [\"mod.self.Self\"]}, \"mixins\": [\"self.mixins.json\"]";
		byte[] mixins = text(mixins("mod.self.mixin", "GongMixin"));
		assertEquals(List.of(), bring(jar("self", "mod/self", Map.of("fabric.mod.json", text(about("self", uses)), "self.mixins.json", mixins))).problems());
		assertEquals(List.of("here gong gong", "there gong"), Self.HEARD, "the game does not see them before all mods have started");
		assertEquals("gong gong", new Gong().hit());
		SwitchBoard.set("self", false);
		assertEquals("gong", new Gong().hit());
	}

	/** Their library has already built its code for all components. */
	@Test
	@Order(3)
	void componentsNeedTheStart() throws Exception {
		String adds = "\"custom\": {\"cardinal-components\": [\"some:component\"]}";
		assertEquals(List.of(), bring(jar("cardinal-components-base", null, ""), jar("early-component", null, adds)).problems());
		assertTrue(refuse(jar("late-component", null, adds)).getMessage().contains("adds components"));
	}

	/** Fabric API can do it for a game without such a mod. */
	@Test
	@Order(3)
	void onlyOneModDrawsTheBlocks() throws Exception {
		String draws = "\"custom\": {\"fabric-renderer-api-v1:contains_renderer\": true}";
		RendererManager.registerRenderer("simple");
		assertEquals(List.of(), bring(jar("painter", "mod/q", "\"entrypoints\": {\"main\": [\"mod.q.Painter\"]}, " + draws)).problems());
		assertEquals("painter", RendererManager.getRenderer());
		assertTrue(refuse(jar("second-painter", null, draws)).getMessage().contains("painter draws the blocks already"));
	}

	private static List<String> names(BitSet gates) {
		return gates.stream().mapToObj(Gates::nameOf).sorted().toList();
	}

	@Test
	@Order(4)
	void aBrokenModStaysOff() throws Exception {
		SwitchBoard.set("mod-a", false);
		List<String> steps = new ArrayList<>();
		LiveLoader.afterStart(() -> steps.add("the next one runs"));
		LiveLoader.afterStart(() -> {
			throw new IllegalStateException("one step fails");
		});
		LiveLoader.afterStart(() -> steps.add("the newest one is the first"));
		Joined joined = bring(jar("mod-h", "mod/h", "\"entrypoints\": {\"main\": [\"mod.h.ModH\"]}, \"depends\": {\"mod-a\": \"*\"}"), jar("mod-n", null, "\"depends\": {\"mod-h\": \"*\"}"));
		assertEquals(Set.of("mod-h", "mod-n"), joined.broken());
		assertEquals(Set.of(), joined.on());
		assertEquals(Set.of(), joined.woken());
		assertEquals(2, joined.problems().size());
		assertEquals(List.of("the newest one is the first", "the next one runs"), steps);
		assertFalse(Gates.isOn("mod-h") || Gates.isOn("mod-n") || Gates.isOn("mod-a"));
		SwitchBoard.set("mod-a", true);
	}

	/** Some of what a mod does at the start of the game only runs when it is on, and the game has to take that, too. */
	@Test
	@Order(4)
	void startsOnceMoreForWhatComesLater() {
		List<String> steps = new ArrayList<>();
		LiveLoader.whileStarting(() -> {
			LiveLoader.afterStart(() -> steps.add("closed " + LiveLoader.isStarting()));
			LiveLoader.whileStarting(() -> steps.add("inside " + LiveLoader.isStarting()));
			steps.add("open " + LiveLoader.isStarting());
		});
		assertEquals(List.of("inside true", "open true", "closed true"), steps);
		assertFalse(LiveLoader.isStarting());

		IllegalStateException problem = assertThrows(IllegalStateException.class, () -> LiveLoader.whileStarting(() -> LiveLoader.afterStart(() -> {
			throw new IllegalStateException("not closed");
		})));
		assertTrue(problem.getMessage().contains("not closed"));
		assertThrows(ArithmeticException.class, () -> LiveLoader.whileStarting(() -> {
			throw new ArithmeticException();
		}));
		assertFalse(LiveLoader.isStarting());
	}

	@Test
	@Order(5)
	void joinsWithBoostAfterItWasRefused() throws Exception {
		Path jar = modE();
		assertTrue(refuse(jar).getMessage().contains("Boost"));
		assertEquals(1, old.doors());
		Boost.start(game);
		SwitchBoard.set("mod-a", false);

		Joined joined = bring(jar);
		System.out.println("INFO joined in " + joined.nanos() / 1_000_000 + " ms");
		assertEquals(List.of(), joined.problems());
		assertEquals(Set.of("mod-e", "mod-f"), joined.on());
		assertEquals(Set.of("mod-a"), joined.woken());
		assertTrue(Gates.isOn("mod-a"));
		assertEquals(List.of("early e", "main of e", "shelf", "MOD-E", "client of e"), Shelf.THINGS);
		assertEquals(11, old.doors());
		assertEquals("size5", ModE.peek(old));
		assertEquals("cellar", ModE.peek(new Cellar()));
		assertEquals("me4", ModE.make("me").later().get());

		assertEquals(Set.of("mod-f", "mod-e"), SwitchBoard.set("mod-f", false).moved());
		assertEquals(1, old.doors());
		SwitchBoard.set("mod-a", false);
		assertEquals(Set.of("mod-a"), SwitchBoard.back("mod-a", Set.of("mod-e")).moved(), "mod-e needs mod-f too");
		SwitchBoard.set("mod-e", true);
		assertTrue(Gates.isOn("mod-f"));
		assertEquals(11, old.doors());
	}

	@Order(6)
	@ParameterizedTest(name = "{1}")
	@MethodSource("tooClosed")
	void evenBoostDoesNotOpenEverything(String classes, String line, String reason) throws IOException {
		checkTooClosed(classes, line, reason);
	}

	@Test
	@Order(7)
	void mixinsStillFitIntoWhatWasOpened() throws Exception {
		assertEquals("a gray door", new Safe().look());
		assertEquals("dust7", ModG.peek(new Attic()));
		assertEquals(Set.of("mod-rust"), bring(jar("mod-rust", "mod/rust", Map.of(
				"mod-rust.mixins.json", text(mixins("mod.rust.mixin", "SafeMixin\", \"AtticMixin")),
				"fabric.mod.json", text(about("mod-rust", "\"mixins\": [\"mod-rust.mixins.json\"]"))))).on());
		assertEquals("a rusty gray door", new Safe().look());
		assertEquals("dust8", ModG.peek(new Attic()));
		SwitchBoard.set("mod-rust", false);
		assertEquals("a gray door", new Safe().look());
		assertEquals("dust7", ModG.peek(new Attic()));
	}

	@Test
	@Order(7)
	void looksAgainIfSomebodyWasFaster() throws Exception {
		NewMods first = loader.look(List.of(jar("mod-x", null, "")));
		NewMods second = loader.look(List.of(jar("mod-y", null, "\"breaks\": {\"mod-x\": \"*\"}")));
		assertEquals(Set.of("mod-x"), loader.join(first).on());
		assertThrows(NotLiveException.class, () -> loader.join(second));
		assertThrows(NotLiveException.class, () -> loader.join(first), "twice");
	}

	/** The class is loaded, so Java never calls what the mod writes in its place. The parent looks for it itself. */
	@Test
	@Order(7)
	void replacesWhatOnlyTheGameCouldChange() throws Exception {
		assertEquals("lid, latch2", chest.look());
		assertEquals(Set.of("mod-m"), bring(withTweaks("mod-m", "mod/m", """
				accessWidener v2 official
				extendable method mini/game/Chest lid ()Ljava/lang/String;
				extendable method mini/game/Chest latch (I)Ljava/lang/String;
				extendable method mini/game/Room clean (Ljava/lang/String;)Ljava/lang/String;
				""")).on());
		assertEquals("gold lid, tight latch3", ModM.look());
		assertEquals("my gold lid, tight latch3", ModM.own());
		assertEquals("lid, latch2", chest.look());
		assertEquals("lid, latch2", new Chest().look());
		assertEquals("lid, latch5", ModM.peek(chest));
		Room dirty = ModM.dirty();
		dirty.put(" b ");
		assertEquals(List.of(" b ?"), dirty.sorted());
	}

	private static Path again(String version) throws IOException {
		return jar("again-" + version, "mod/again", Map.of(
				"mod-again.mixins.json", text(mixins("mod.again.mixin", "TitleMixin")),
				"fabric.mod.json", text("""
						{"schemaVersion": 1, "id": "mod-again", "version": "%s", "entrypoints": {"main": ["mod.again.Again"]},
						"mixins": ["mod-again.mixins.json"], "depends": {"mod-g": "*"}}""".formatted(version))));
	}

	private static Joined replace(Path jar) throws NotLiveException {
		return loader.join(loader.lookAgain(List.of(jar)));
	}

	/** The title, the hooks and the loader all know only this version. */
	private static void onlyRuns(String version, String title) {
		assertEquals(title + " of " + version, new Porch().title());
		assertEquals(List.of("g", "again " + version), ModG.heard());
		assertEquals(version, FabricLoader.getInstance().getModContainer("mod-again").orElseThrow().getMetadata().getVersion().getFriendlyString());
		assertEquals(1, FabricLoader.getInstance().getEntrypointContainers("main", ModInitializer.class).stream()
				.filter(entry -> entry.getProvider().getMetadata().getId().equals("mod-again")).count());
		assertEquals(1, FabricLoader.getInstance().getAllMods().stream().filter(mod -> mod.getMetadata().getId().equals("mod-again")).count());
	}

	@Test
	@Order(8)
	void aRunningModIsReplacedByAnotherVersionOfItself() throws Exception {
		String title = new Porch().title();
		assertEquals(Set.of("mod-again"), bring(again("1.0.0")).on());
		onlyRuns("1.0.0", title);

		Joined joined = replace(again("2.0.0"));
		assertEquals(List.of(), joined.problems());
		assertEquals(Set.of(), joined.broken());
		onlyRuns("2.0.0", title);

		SwitchBoard.set("mod-again", false);
		assertEquals(title, new Porch().title());
		assertEquals(List.of("g"), ModG.heard());
		SwitchBoard.set("mod-again", true);
		onlyRuns("2.0.0", title);

		assertEquals(List.of(), replace(again("1.0.0")).problems(), "down again");
		onlyRuns("1.0.0", title);
		assertEquals(List.of(), replace(again("1.0.0")).problems(), "the same once more");
		onlyRuns("1.0.0", title);

		SwitchBoard.set("mod-again", false);
		replace(again("2.0.0"));
		assertFalse(Gates.isOn("mod-again"), "what was off stays off");
		assertEquals(title, new Porch().title());
		SwitchBoard.set("mod-again", true);
		onlyRuns("2.0.0", title);
	}

	private static Path lib(String version) throws IOException {
		return jar("lib-" + version, "mod/lib", Map.of("fabric.mod.json", text("""
				{"schemaVersion": 1, "id": "mod-lib", "version": "%s", "entrypoints": {"main": ["mod.lib.Lib"]}}""".formatted(version))));
	}

	private static String version(String id) {
		return FabricLoader.getInstance().getModContainer(id).orElseThrow().getMetadata().getVersion().getFriendlyString();
	}

	@Test
	@Order(9)
	void aModThatOthersCallByNameStaysForThem() throws Exception {
		Path newer = jar("mod-g2", "mod/g", Map.of("fabric.mod.json", text("{\"schemaVersion\": 1, \"id\": \"mod-g\", \"version\": \"2.0.0\"}")));
		assertEquals(List.of(), replace(newer).problems());
		assertEquals("2.0.0", version("mod-g"));
		assertEquals(List.of("g", "again 2.0.0"), ModG.heard(), "mod-again still has the old one, with its event");

		assertEquals(List.of(), bring(jar("mod-user", "mod/user", "\"depends\": {\"mod-again\": \"*\"}")).problems());
		assertEquals("2.0.0", User.ask(), "it calls the copy of mod-again that replaced the first one");
	}

	@Test
	@Order(9)
	void aNewerLibraryComesBesideTheOneInUse() throws Exception {
		assertEquals(List.of(), bring(lib("1.0.0"), jar("mod-runner", "mod/runner", "\"depends\": {\"mod-lib\": \"*\"}")).problems());
		assertEquals("1.0.0", Runner.ask());

		Joined joined = bring(lib("2.0.0"));
		assertEquals(List.of(), joined.problems());
		assertEquals(Set.of(), joined.broken());
		assertEquals("2.0.0", version("mod-lib"));
		assertEquals("1.0.0", Runner.ask(), "who runs keeps the old one");
		assertEquals(1, FabricLoader.getInstance().getAllMods().stream().filter(mod -> mod.getMetadata().getId().equals("mod-lib")).count());

		assertEquals(List.of(), bring(jar("mod-late", "mod/late", "\"depends\": {\"mod-lib\": \">=2.0.0\"}")).problems());
		assertEquals("2.0.0", Late.ask(), "who joins now gets the new one");

		assertTrue(refuse(lib("0.5.0")).getMessage().contains("which is newer than 0.5.0"));
		assertTrue(refuse(lib("2.0.0")).getMessage().contains("running already"));

		SwitchBoard.set("mod-lib", false);
		assertFalse(Gates.isOn("mod-lib"));
		SwitchBoard.set("mod-lib", true);
	}

	@Test
	@Order(10)
	void aModBringsANewerLibraryInItsJar() throws Exception {
		Path inner = lib("3.0.0");
		byte[] library = Files.readAllBytes(inner);
		Files.delete(inner);
		Path carrier = jar("mod-carrier", "mod/carrier", Map.of("META-INF/jars/lib.jar", library, "fabric.mod.json",
				text(about("mod-carrier", "\"depends\": {\"mod-lib\": \">=3.0.0\"}, \"jars\": [{\"file\": \"META-INF/jars/lib.jar\"}]"))));
		assertEquals(List.of(), bring(carrier).problems());
		assertEquals("3.0.0", version("mod-lib"));
		assertEquals("3.0.0", Carrier.ask());
		assertEquals("1.0.0", Runner.ask());
		assertEquals("2.0.0", Late.ask());
	}

	@Test
	@Order(10)
	void takesWhatAPluginGivesToMixinWhileItIsAsked() throws Exception {
		Path jar = jar("mod-plugin", "mod/plugin", Map.of(
				"mod-plugin.mixins.json", text("{\"required\": true, \"package\": \"mod.plugin.mixin\", \"plugin\": \"mod.plugin.Plugin\", \"mixins\": []}"),
				"mod-plugin-more.mixins.json", text(mixins("mod.plugin.more", "KettleMixin")),
				"fabric.mod.json", text(about("mod-plugin", "\"mixins\": [\"mod-plugin.mixins.json\"]"))));
		Kettle kettle = new Kettle(List.of(), "red", 1);
		assertEquals(List.of(), bring(jar).problems());
		assertEquals("whistling red kettle", kettle.describe());
		SwitchBoard.set("mod-plugin", false);
		assertEquals("red kettle", kettle.describe());
	}

	@Test
	@Order(10)
	void whatReplacesTheChunksWaitsForARestart() throws Exception {
		Path jar = jar("chunks", null, Map.of("fabric.mod.json", text(about("c2me-rewrites-chunk-system", ""))));
		assertTrue(refuse(jar).getMessage().contains("how the game keeps its chunks"));
	}

	@Test
	@Order(10)
	void whatReplacesTheLightCannotJoinAnOpenWorld() throws Exception {
		Path jar = jar("light", null, Map.of("fabric.mod.json", text(about("scalablelux", ""))));
		LiveLoader.knowWorld(() -> true);
		try {
			assertTrue(refuse(jar).getMessage().contains("the light of a world"));
		} finally {
			LiveLoader.knowWorld(() -> false);
		}
	}

	@Test
	@Order(10)
	void joinsWhileAThreadOfTheModLoadsAClass() throws Exception {
		Path jar = jar("mod-busy", "mod/busy", Map.of(
				"mod-busy.mixins.json", text("{\"required\": true, \"package\": \"mod.busy.mixin\", \"plugin\": \"mod.busy.Busy\", \"mixins\": [\"KettleMixin\"]}"),
				"fabric.mod.json", text(about("mod-busy", "\"mixins\": [\"mod-busy.mixins.json\"]"))));
		Kettle kettle = new Kettle(List.of(), "red", 1);
		assertEquals(List.of(), bring(jar).problems());
		assertEquals("busy red kettle", kettle.describe());
		assertTrue(Busy.waited);
		Busy.worker.join(10_000);
		assertEquals("helped", Busy.result);
		SwitchBoard.set("mod-busy", false);
		assertEquals("red kettle", kettle.describe());
	}

	@Test
	@Order(10)
	void runsWhatAModHasMissedAtTheStartOfTheGame() throws Exception {
		Path jar = jar("mod-first", "mod/first", Map.of("mod-first.mixins.json", text(mixins("mod.first.mixin", "GameMixin")),
				"fabric.mod.json", text(about("mod-first", "\"mixins\": [\"mod-first.mixins.json\"], \"entrypoints\": {\"main\": [\"mod.first.First\"]}"))));
		assertEquals(List.of(), bring(jar).problems());
		assertEquals(List.of("head", "main"), First.STEPS);
		assertEquals(List.of(0), Game.STARTS);
	}

	/** The same version, but another file, like two mods that were built with different tools. */
	@Test
	@Order(11)
	void twoModsBringTheSameLibrary() throws Exception {
		assertEquals("3.0.0", version("mod-lib"), "another mod has brought it");
		Path inner = jar("lib-other", "mod/lib", Map.of("other.txt", text("built elsewhere"), "fabric.mod.json",
				text("{\"schemaVersion\": 1, \"id\": \"mod-lib\", \"version\": \"3.0.0\", \"entrypoints\": {\"main\": [\"mod.lib.Lib\"]}}")));
		byte[] library = Files.readAllBytes(inner);
		Files.delete(inner);
		Path porter = jar("mod-porter", "mod/porter", Map.of("META-INF/jars/lib.jar", library, "fabric.mod.json",
				text(about("mod-porter", "\"depends\": {\"mod-lib\": \">=3.0.0\"}, \"jars\": [{\"file\": \"META-INF/jars/lib.jar\"}]"))));
		assertEquals(List.of(), bring(porter).problems());
		assertEquals("3.0.0", Porter.ask());
	}

	@Test
	@Order(12)
	void cleansUpAtTheNextStart() throws IOException {
		Path other = Files.createDirectories(game.resolve("other"));
		Path copy = Files.createDirectories(other.resolve("livemods/live/0123")).resolve("mod.jar");
		Files.writeString(copy, "old");
		new LiveLoader(other).clean();
		assertFalse(Files.exists(other.resolve("livemods/live")));
		assertTrue(Files.exists(other.resolve("livemods")));
	}
}
