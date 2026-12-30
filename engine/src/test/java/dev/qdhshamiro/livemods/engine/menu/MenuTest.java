package dev.qdhshamiro.livemods.engine.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.menu.Desk.Tone;
import dev.qdhshamiro.livemods.engine.menu.Game.Pack;
import dev.qdhshamiro.livemods.engine.menu.Input.Key;
import dev.qdhshamiro.livemods.engine.source.Kind;
import dev.qdhshamiro.livemods.engine.source.Project;
import mod.a.ModA;

/** Clicks through the menu like a player, with the small mods of the other tests. */
class MenuTest {
	private static final String A = "mod-a";
	private static final String B = "mod-b";
	private static final List<String> PAGES = List.of("Mods", "Browse", "Packs", "Profiles", "Settings");

	@TempDir(cleanup = CleanupMode.NEVER)
	Path temp;
	private Stage stage;

	@BeforeEach
	void open() throws IOException {
		stage = new Stage(temp);
		stage.desk.started();
		stage.desk.tick();
		for (int i = 0; i < 45; i++) {
			stage.projects.add(new Project("Modrinth", "project-" + i, Kind.MOD, "Project " + i, "Does a lot of things that are explained in this rather long text. ".repeat(4), "somebody", 12_345 * i, null, URI.create("https://example.net/" + i)));
		}
	}

	@AfterEach
	void everybodyOn() {
		Gates.set(A, true);
		Gates.set(B, true);
	}

	@Test
	void everyPageFitsEveryWindow() {
		stage.desk.save("A profile with a name that is much longer than anybody would ever need for one of these");
		stage.desk.turn(mod(A));
		for (int i = 0; i < 4; i++) stage.desk.say("Something has happened that takes quite a few words to explain, number " + i, Tone.WARNING, "Restart now", () -> { });
		for (int[] size : new int[][] {{1920, 1080, 2}, {3840, 2160, 5}, {854, 480, 2}, {640, 480, 2}, {320, 240, 2}, {1, 1, 2}}) {
			stage.width = size[0];
			stage.height = size[1];
			stage.scale = size[2];
			for (int page = 0; page < PAGES.size(); page++) {
				tab(page);
				stage.frame(stage.last.width() / 2, stage.last.height() / 2);
			}
			for (Dialog dialog : List.of(new ModDetails(stage.menu, mod(A)), new ProjectDetails(stage.menu, stage.projects.get(1)), new ProfileDetails(stage.menu, stage.desk.profiles().get(0).name()), new LauncherDialog(stage.menu))) {
				stage.menu.show(dialog);
				stage.frame(stage.last.width() / 2, stage.last.height() / 2);
				if (size[0] >= 640) {
					for (ImageCanvas.Text text : stage.last.texts) assertTrue(text.x() < stage.last.width() && text.y() < stage.last.height(), text + " is outside of " + size[0]);
				}
			}
			stage.menu.close();
		}
	}

	/** The mods of another launcher come into the running game, what it does not have goes off. */
	@Test
	void aProfileOfAnotherLauncherIsLoaded() throws IOException, InterruptedException {
		Path mods = Files.createDirectories(temp.resolve("other/PvP/mods"));
		for (String name : List.of("k-one", "k-two")) {
			try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(mods.resolve(name + ".jar")))) {
				zip.putNextEntry(new ZipEntry("fabric.mod.json"));
				zip.write(("{\"schemaVersion\": 1, \"id\": \"" + name + "\", \"version\": \"1\"}").getBytes());
			}
		}
		stage.menu.drop(List.of(mods.getParent()));
		stage.settle(-1, -1); // the question slides in
		stage.click("Add");
		look();
		assertTrue(stage.desk.missing(stage.desk.profiles().get(0)).isEmpty());
		assertTrue(Gates.isOn("k-one") && Gates.isOn("k-two"));
		assertFalse(Gates.isOn(A));
		assertEquals("PvP", stage.desk.profiles().get(0).name());
		assertTrue(stage.desk.isActive(stage.desk.profiles().get(0)));
		assertTrue(stage.shows("2 mods came into the game"));
		stage.desk.load(mods, "PvP");
		assertEquals(1, stage.desk.profiles().size(), "the same folder is the same profile");
	}

	private Desk.Mod mod(String id) {
		return stage.desk.mods().stream().filter(mod -> mod.item().id().equals(id)).findFirst().orElseThrow();
	}

	/** Pages are chosen with the mouse, also where only their pictures are. */
	private void tab(int page) {
		stage.frame(-1, -1);
		float width = Math.min(660, stage.last.width() - 20);
		float height = Math.min(410, stage.last.height() - 20);
		stage.click((stage.last.width() - width) / 2 + 15, (stage.last.height() - height) / 2 + (width >= 460 ? 34 : 8) + page * 22 + 10);
	}

	@Test
	void aClickTurnsAModOffAndOn() {
		stage.click(A);
		assertFalse(Gates.isOn(A));
		assertTrue(Gates.isOn(B));
		assertTrue(stage.shows(A + " off"), "what can be taken back");
		stage.click(A);
		assertTrue(Gates.isOn(A));
	}

	/** Threads that end a moment later are nothing to tell. */
	@Test
	void whatGoesOnIsShown() throws InterruptedException {
		CountDownLatch end = new CountDownLatch(1);
		CountDownLatch there = new CountDownLatch(1);
		Thread thread = new Thread(ModA.worker(() -> {
			there.countDown();
			try {
				return end.await(1, TimeUnit.MINUTES);
			} catch (InterruptedException e) {
				return false;
			}
		}), "counts sheep");
		thread.start();
		there.await();
		try {
			stage.click(A);
			look();
			assertEquals(Desk.State.OFF, mod(A).state());
			look();
			assertEquals(Desk.State.PARTLY, mod(A).state());
			stage.menu.show(new ModDetails(stage.menu, mod(A)));
			assertTrue(stage.shows("A thread of it goes on: counts sheep."));
			stage.menu.close();
			stage.click(A);
			assertEquals(Desk.State.LIVE, mod(A).state());
			stage.click(A);
		} finally {
			end.countDown();
			thread.join();
		}
		look();
		assertEquals(Desk.State.OFF, mod(A).state());
	}

	/** Opening the menu always looks again. */
	private void look() {
		stage.menu.closed();
		stage.menu.opened();
		stage.desk.tick();
	}

	@Test
	void nothingChangesInTheMiddleOfAFrame() {
		stage.waits = true;
		stage.click(A);
		assertTrue(Gates.isOn(A));
		stage.waits = false;
		stage.waiting.forEach(Runnable::run);
		assertFalse(Gates.isOn(A));
	}

	@Test
	void droppedFilesOnlyComeInAfterAQuestion() throws IOException {
		Path pack = temp.resolve("from-somewhere.zip");
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(pack))) {
			zip.putNextEntry(new ZipEntry("shaders/final.fsh"));
		}
		Path copy = temp.resolve("shaderpacks/from-somewhere.zip");
		stage.menu.drop(List.of(temp.resolve("holiday.png")));
		assertFalse(stage.shows("Add this file?"));
		stage.menu.drop(List.of(pack, temp.resolve("holiday.png")));
		assertTrue(stage.shows("Add this file?"));
		assertTrue(stage.shows("from-somewhere.zip"));
		stage.click("Cancel");
		assertFalse(Files.exists(copy));
		stage.menu.drop(List.of(pack));
		stage.click("Add");
		assertTrue(Files.exists(copy));
		assertFalse(stage.shows("Add this file?"));
	}

	@Test
	void theGameHelpsWithLettersTheMenuDoesNotHave() {
		assertEquals(List.of(new Font.Run("Größe – Привет", true)), Font.BODY.runs("Größe – Привет"));
		assertEquals(List.of(new Font.Run("Mod ", true), new Font.Run("日本", false), new Font.Run(" x", true), new Font.Run("😀", false)), Font.TITLE.runs("Mod 日本 x😀"));
		assertEquals(List.of(), Font.BODY.runs(""));
		for (Font font : Font.values()) {
			for (int letter = 0x20; letter < 0xFFFF; letter++) {
				if (Character.isSurrogate((char) letter) || !font.runs(Character.toString(letter)).get(0).ours()) continue;
				if (font != Font.ICON && font != Font.BIG_ICON) assertTrue(ImageCanvas.has(font, letter), font + " has no " + Integer.toHexString(letter));
			}
		}
		for (Icon icon : Icon.values()) assertTrue(ImageCanvas.has(Font.ICON, icon.text.charAt(0)), icon + " is missing");
	}

	@Test
	void undoTakesItBack() {
		stage.click(A);
		stage.click("Undo");
		assertTrue(Gates.isOn(A));
		stage.click(B);
		stage.key(Key.UNDO);
		assertTrue(Gates.isOn(B));
	}

	@Test
	void theKeyboardIsEnough() {
		for (int i = 0; i < 40 && Gates.isOn(A); i++) {
			stage.key(Key.TAB);
			if (stage.menu.focus().equals("mod:" + mod(A).item().key())) stage.key(Key.ENTER);
		}
		assertFalse(Gates.isOn(A));
	}

	@Test
	void typingSearches() {
		stage.type("mod-b");
		assertFalse(stage.shows("mod-a"));
		assertTrue(stage.shows("1.0.0"));
		stage.key(Key.UNDO);
		IntStream.range(0, 5).forEach(i -> stage.key(Key.BACKSPACE));
		assertTrue(stage.shows("mod-a"));
		stage.clipboard = "nothing like this";
		stage.key(Key.PASTE);
		stage.click("Search on Modrinth");
		assertTrue(stage.shows("Nothing found") || stage.shows("Looking"));
	}

	@Test
	void escapeClosesWhatIsInFront() {
		stage.menu.show(new ModDetails(stage.menu, mod(A)));
		stage.frame(-1, -1);
		assertTrue(stage.shows("Turns off and on right away."));
		stage.click(B);
		assertTrue(Gates.isOn(B), "the page behind does not hear the click");
		assertFalse(stage.shows("Turns off and on right away."), "but the dialog goes away");
		stage.menu.show(new ModDetails(stage.menu, mod(A)));
		assertTrue(stage.key(Key.ESCAPE));
		assertFalse(stage.key(Key.ESCAPE));
	}

	@Test
	void aMessageLiesAboveThePage() {
		stage.width = 400;
		stage.height = 300;
		stage.desk.say("One", Tone.BAD);
		stage.desk.say("Two", Tone.BAD, "Do it", () -> stage.calls.add("did it"));
		stage.click("Do it");
		assertEquals(List.of("did it"), stage.calls);
		stage.click("One");
		assertEquals(List.of(), stage.desk.toasts());
		assertTrue(Gates.isOn(A) && Gates.isOn(B));
	}

	@Test
	void browseAsksOnceTheTypingStops() throws InterruptedException {
		tab(1);
		assertEquals(List.of("search  MOD 0"), stage.calls);
		for (String letter : "Project 1".split("")) stage.type(letter);
		assertEquals(1, stage.calls.size());
		stage.settle(-1, -1);
		assertEquals(List.of("search  MOD 0", "search Project 1 MOD 0"), stage.calls);
		stage.click("Shaders");
		assertEquals("search Project 1 SHADER 0", stage.calls.get(2));
	}

	@Test
	void theListGetsLongerNearItsEnd() throws InterruptedException {
		tab(1);
		for (int i = 0; i < 10; i++) {
			stage.menu.input().scroll(-10);
			stage.settle(stage.last.width() / 2, stage.last.height() / 2);
		}
		assertEquals(List.of("search  MOD 0", "search  MOD 20", "search  MOD 40"), stage.calls);
		assertTrue(stage.shows("Project 44"));
	}

	@Test
	void aLinkIsOpenedAndNotSearched() throws InterruptedException {
		tab(1);
		stage.clipboard = "https://modrinth.com/mod/project-7";
		stage.key(Key.PASTE);
		stage.key(Key.ENTER);
		assertEquals("link https://modrinth.com/mod/project-7", stage.calls.get(1));
		assertTrue(stage.shows("Project 7"));
		assertFalse(stage.shows("Project 8"));
	}

	@Test
	void curseForgeWantsAKey() {
		tab(1);
		stage.click("CurseForge");
		stage.click("Search in the browser");
		assertTrue(stage.calls.get(1).startsWith("browse https://www.curseforge.com/"), stage.calls.toString());
		stage.click("Add a key");
		stage.click("Paste the key here");
		stage.type("$2a$10$secret");
		assertFalse(stage.shows("secret"));
		stage.key(Key.ENTER);
		assertEquals("$2a$10$secret", stage.settings.curseForgeKey());
		stage.click("Remove key");
		assertEquals("", stage.settings.curseForgeKey());
	}

	@Test
	void aProfileIsSavedUsedAndDeleted() {
		stage.click(A);
		tab(3);
		stage.type("PvP");
		stage.key(Key.ENTER);
		tab(0);
		stage.click(A);
		stage.click(B);
		tab(3);
		stage.click("Turn on");
		assertFalse(Gates.isOn(A));
		assertTrue(Gates.isOn(B));
		assertFalse(stage.shows("Turn on"));

		stage.menu.show(new ProfileDetails(stage.menu, "PvP"));
		stage.click("Address, for example mc.example.net");
		stage.type("MC.Example.net");
		stage.key(Key.ENTER);
		assertEquals(1, stage.desk.profiles().get(0).servers().size());
		stage.click("Delete");
		assertEquals(1, stage.desk.profiles().size());
		stage.click("Really delete");
		assertEquals(0, stage.desk.profiles().size());
	}

	@Test
	void aServerTurnsItsProfileOn() {
		stage.click(A);
		stage.desk.save("PvP");
		stage.desk.setServer(stage.desk.profiles().get(0), "mc.example.net", true);
		stage.click(A);
		stage.desk.joins("mc.example.net");
		assertFalse(Gates.isOn(A));
		assertTrue(stage.calls.contains("tell Profile PvP is on"), stage.calls.toString());
		stage.desk.leaves();
		assertTrue(Gates.isOn(A));
	}

	@Test
	void packsTurnOnAndShadersNeedIris() {
		stage.packs.add(new Pack(Kind.RESOURCE_PACK, "a", "Low Fire", "", false, null));
		tab(2);
		stage.click("Low Fire");
		assertEquals(List.of("Low Fire on"), stage.calls);
		stage.click("Shaders");
		stage.click("Find Iris");
		assertTrue(stage.shows("Modrinth"));
	}

	@Test
	void theSettingsAreKept() throws IOException {
		tab(4);
		boolean boost = stage.settings.boost();
		stage.frame(-1, -1);
		ImageCanvas.Text title = stage.last.texts.stream().filter(text -> text.text().equals("Boost")).findFirst().orElseThrow();
		stage.click(stage.last.width() / 2 + 660 / 2 - 24, title.y() + 8);
		assertEquals(!boost, stage.settings.boost());
		stage.click("Open mods folder");
		stage.click("Restart");
		stage.click("GitHub");
		assertEquals(List.of("open mods", "restart", "browse https://github.com/QDHShamiro/LiveMods"), stage.calls);
	}
}
