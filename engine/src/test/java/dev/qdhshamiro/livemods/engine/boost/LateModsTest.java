package dev.qdhshamiro.livemods.engine.boost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.FabricUtil;

import dev.qdhshamiro.livemods.engine.boot.AlwaysOn;
import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import mini.game.Bank;
import mini.game.Alley;
import mini.game.Bell;
import mini.game.Body;
import mini.game.BookShelf;
import mini.game.Bridge;
import mini.game.Castle;
import mini.game.Cellar;
import mini.game.Desk;
import mini.game.Dish;
import mini.game.Farmer;
import mini.game.Game;
import mini.game.Guest;
import mini.game.Hammer;
import mini.game.Hut;
import mini.game.Item;
import mini.game.Kettle;
import mini.game.Kitchen;
import mini.game.Lamp;
import mini.game.Lobby;
import mini.game.Menu;
import mini.game.Moss;
import mini.game.Named;
import mini.game.Plant;
import mini.game.Porch;
import mini.game.Room;
import mini.game.Sack;
import mini.game.Shed;
import mini.game.Shelf;
import mini.game.Finder;
import mini.game.Spice;
import mini.game.Tap;
import mini.game.Stage;
import mini.game.Stove;
import mini.game.Street;
import mini.game.Ticket;
import mini.game.Taste;
import mini.game.Teapot;
import mini.game.Weed;
import mini.game.Tool;
import mini.game.Tourist;
import mini.game.Tower;
import mini.game.Wheat;
import mod.a.Guests;
import mod.c.ByName;
import mod.c.ModC;
import mod.c.Painter;
import mod.c.Resizable;
import mod.d.ModD;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** Two mods join after the game has loaded and used the classes they change. The order matters, like in a real game. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LateModsTest {
	private static final List<Path> C = paths("mini.modC");
	private static final List<Path> D = paths("mini.modD");

	/** Made before the first mod joins. */
	private static Room old;
	private static Cellar oldCellar;
	private static Game oldGame;
	private static Porch oldPorch;
	private static Lobby oldLobby;
	private static Castle oldCastle;

	private static List<Path> paths(String property) {
		return Stream.of(System.getProperty(property).split(File.pathSeparator)).map(Path::of).toList();
	}

	private static void join(String file, String mod, List<Path> paths) throws NotLiveException {
		AlwaysOn.MODS.joins(mod);
		LateMods.join(List.of(new MixinFile(file, mod, FabricUtil.COMPATIBILITY_LATEST)), paths, new LateTweaks());
	}

	@BeforeAll
	static void gameRuns(@TempDir(cleanup = org.junit.jupiter.api.io.CleanupMode.NEVER) Path folder) throws Exception {
		assertNull(LiveEngine.problem());
		old = new Room(4);
		oldCellar = new Cellar();
		oldGame = new Game();
		assertEquals(16, oldGame.armor());
		oldPorch = new Porch(5);
		assertEquals(5, oldPorch.lamps());
		assertEquals("{wrapped x}", oldPorch.wrapped("x"));
		assertEquals("<called x>", oldPorch.called("x"));
		assertEquals("no x", oldPorch.redirected("x"));
		assertEquals("a porch", oldPorch.title());
		assertEquals(1, new Hut().empty());
		assertEquals(List.of("soup"), Menu.dishes());
		LateStart.OVER.add("mod.c.mixin.menu.OverMixin");
		untouched(old);
		for (List<Path> paths : List.of(C, D)) paths.forEach(path -> FabricLauncherBase.getLauncher().addToClassPath(path));
		assertThrows(NotLiveException.class, () -> join("mod-c.mixins.json", "mod-c", C), "without Boost");
		untouched(old);
		Boost.start(folder);
		oldLobby = new Lobby(" main ", new Desk("oak"), 3);
		oldCastle = new Castle();
		Bridge.lower(2);
		LateObjects.know(() -> Stream.of(oldLobby, null, oldCastle), Desk.class, Lobby.class, Tower.class, Castle.class, Bridge.class);
		LateObjects.knowCall(Bridge.class, "lower");
		LateObjects.value(String.class, () -> "later");
		LateObjects.OVER.add("mod.c.mixin.once.LobbyMixin.over");
		assertTrue(Boost.isOn());
	}

	private static void untouched(Room room) {
		assertEquals("room", room.describe());
		assertEquals("exit", room.sign());
		assertEquals(3, room.windows(3));
		assertEquals(1, room.weight());
		assertEquals(2.5, room.height());
		assertEquals("nobody4", room.later().get());
	}

	@Order(1)
	@ParameterizedTest
	@ValueSource(strings = {"Inherited", "Between", "JavaInterface", "Missing"})
	void saysNoAndChangesNothing(String name) {
		Map<String, List<Hook>> hooks = HookRegistry.all();
		NotLiveException problem = assertThrows(NotLiveException.class, () -> join("no-" + name + ".mixins.json", "mod-c", C));
		System.out.println("INFO " + name + ": " + problem.getMessage());
		assertNotNull(problem.getMessage());
		assertEquals(hooks, HookRegistry.all());
		untouched(old);
		untouched(new Room());
	}

	@Order(1)
	@Test
	void tellsWhyJavaDoesNotTakeAClass() throws Exception {
		ClassNode room = Reshaper.read(Boost.codeOf(Set.of(Room.class)).get(Room.class), 0);
		room.methods.add(Members.method(room, "describe", "()Ljava/lang/String;"));
		ClassWriter writer = new ClassWriter(0);
		room.accept(writer);
		ClassFormatError problem = assertThrows(ClassFormatError.class, () -> Boost.replace(Map.of(Room.class, writer.toByteArray())));
		assertTrue(problem.getMessage().contains("describe") && problem.getMessage().contains("mini/game/Room"), problem.getMessage());
		untouched(old);
	}

	/** Java before 22 counts annotations of a record that it has left out, and then does not understand its own answer. */
	@Order(1)
	@Test
	void readsRecordsThatJavaMiscounts() throws Exception {
		Set<Class<?>> types = Set.of(Bell.class, Room.class, Ticket.class);
		Map<Class<?>, byte[]> code = Boost.codeOf(types);
		assertEquals(types, code.keySet());
		assertEquals("[name null, seat null, extras Ljava/util/List<Ljava/lang/String;>;]", Reshaper.read(code.get(Ticket.class), 0).recordComponents.stream()
				.map(part -> part.name + ' ' + part.signature).toList().toString());
		Boost.replace(code);
		assertEquals("Ticket[name=front, seat=3, extras=[]]", new Ticket("front", 3, List.of()).toString());
		untouched(old);
	}

	@Order(1)
	@Test
	void oldClassesCanHaveLinks() throws Exception {
		ClassNode room = Reshaper.read(Boost.codeOf(Set.of(Room.class)).get(Room.class), 0);
		room.version = Opcodes.V1_2;
		byte[] code = Reshaper.write(room);
		Class<?> next = new ClassLoader(Room.class.getClassLoader()) {
			Class<?> load() {
				return defineClass(null, code, 0, code.length);
			}
		}.load();
		assertEquals(Room.class.getName(), next.getName());
	}

	@Order(2)
	@Test
	void modCJoins() throws Exception {
		assertEquals(14, guests(oldPorch));
		assertEquals(101, total());
		List<String> hooks = hooks("mod-a");
		long start = System.nanoTime();
		join("mod-c.mixins.json", "mod-c", C);
		System.out.println("INFO mod-c joined in " + (System.nanoTime() - start) / 1_000_000 + " ms");
		assertEquals(hooks, hooks("mod-a"), "the class went through Mixin once more, but its hooks are the same ones");
	}

	@Order(3)
	@Test
	void addedFieldsWorkForOldObjects() {
		assertEquals(5, ModC.count(old));
		assertEquals(List.of("fresh"), ModC.notes(old));
		old.put("b ");
		old.put("nothing");
		assertEquals(7, ModC.count(old));
		ModC.setCount(old, 20);
		assertEquals(20, ModC.count(old));
		assertEquals(5, ModC.count(oldCellar));
	}

	@Order(3)
	@Test
	void addedFieldsWorkForNewObjects() {
		Room room = new Room(9);
		assertEquals(5, ModC.count(room));
		assertEquals(List.of("fresh", "made with 9"), ModC.notes(room));
		assertEquals(List.of("fresh"), ModC.notes(new Room()));
	}

	@Order(3)
	@Test
	void everyHookWorks() {
		Room room = new Room(4);
		room.put(" z ");
		assertEquals(List.of("z6", "added", " z *4"), room.sorted());
		assertEquals("room of body, counting 6, start", room.describe());
		assertEquals("cellar under a room of body, counting 5, start", new Cellar().describe());
		assertEquals("open", room.open("abc"));
		assertEquals("open", new Room(0).open("master"));
		assertEquals("shut", new Room(0).open("abcdefghijkl"));
		assertEquals(12, room.windows(3));
		assertEquals(24, room.price(3));
		assertEquals(5.0, room.height());
		assertEquals(7, room.doors());
		assertTrue(room.sign().startsWith("way out "), room.sign());
		assertEquals("nobody4", room.later().get());
		assertEquals("room", Room.kind());
	}

	@Order(3)
	@Test
	void addedInterfacesWork() {
		Room room = new Room(4);
		assertEquals("marked (counting 5)", ModC.mark(room));
		assertTrue(ModC.isCounting(room));
		assertTrue(ModC.isCounting(new Cellar()));
		assertFalse(ModC.isCounting(oldGame));
		assertFalse(ModC.isCounting(null));
		assertEquals("counts 5", ModC.pattern(room));
		assertEquals("no", ModC.pattern("text"));
		assertEquals(List.of("marked (counting 5)", "marked (counting 70)", "marked (counting 5)"), ModC.mixed(room));
		assertEquals(1000, ModC.overridden());
		assertThrows(NullPointerException.class, () -> ModC.count(null));
	}

	@Order(3)
	@Test
	void lambdasAndArraysWork() {
		Room a = new Room(1);
		Room b = new Room(2);
		ModC.setCount(a, 3);
		ModC.setCount(b, 1);
		assertEquals(List.of(1, 3), ModC.lambdas(List.of(a, b)));
		Supplier<Integer> bound = ModC.bound(a);
		assertEquals(3, bound.get());
		assertEquals(4 + 73, ModC.plainArray(a, b));
	}

	@Order(3)
	@Test
	void accessorsWork() {
		assertEquals("6 18", ModC.access(new Room(5)));
		int made = ModC.made();
		new Room();
		assertEquals(made + 1, ModC.made());
		assertEquals("me4", ModC.create("me"));
	}

	/** The library of a mod often does this and knows neither the class nor the field. */
	@Order(3)
	@Test
	void findsAddedFieldsByName() throws Throwable {
		for (Room room : List.of(new Room(4), Room.of("somebody"), old)) {
			ModC.setCount(room, 8);
			assertEquals(8, ByName.get(Room.class, "count", room));
			assertEquals(8L, ByName.getLong(Room.class, "count", room));
			ByName.set(Room.class, "count", room, 9);
			assertEquals(9, ModC.count(room));
			ByName.setInt(Room.class, "count", room, 10);
			assertEquals(10, ModC.count(room));
			assertEquals(ModC.notes(room), ByName.get(Room.class, "notes", room));
			LateObjects.write(room, "count", 11);
			assertEquals(11, ModC.count(room));
			assertEquals(11, LateObjects.read(room, "count"));
		}
		ByName.setInt(Room.class, "untouched", old, 3);
		assertEquals(3.0, ByName.get(Room.class, "untouched", old));

		int rooms = (int) ByName.get(Room.class, "rooms", null);
		ByName.setInt(Room.class, "rooms", null, rooms + 1);
		assertEquals("way out " + (rooms + 1), old.sign());
		assertEquals("somebody", ByName.get(Room.class, "owner", Room.of("somebody")));
		NoSuchFieldException problem = assertThrows(NoSuchFieldException.class, () -> ByName.get(Room.class, "nothing", old));
		assertEquals("nothing", problem.getMessage());
		assertThrows(NoSuchFieldException.class, () -> ByName.get(Game.class, "count", oldGame));

		assertEquals(rooms + 1, ByName.next(Room.class, "rooms"));
		assertEquals(rooms + 2, ByName.get(Room.class, "rooms", null));
		if (Runtime.version().feature() < 22) return; // before that Java cannot make one
		assertFalse(ByName.change(Room.class, "busy", old, true, false));
		assertTrue(ByName.change(Room.class, "busy", old, false, true));
		assertEquals(true, ByName.get(Room.class, "busy", old));
		assertThrows(NoSuchFieldException.class, () -> ByName.change(Room.class, "nothing", old, false, true));
	}

	@Order(3)
	@Test
	void findsAddedMethodsByName() throws ReflectiveOperationException {
		assertEquals("hoho", ByName.call(Room.class, "twice", "ho"));
		assertThrows(NoSuchMethodException.class, () -> ByName.call(Room.class, "nothing", "ho"));
	}

	@Order(3)
	@Test
	void joinsAClassOtherModsChanged() {
		assertEquals(116, oldGame.armor());
		assertEquals(216, oldGame.armor());
		assertEquals(116, new Game().armor());
	}

	private static int guests(Porch porch) {
		return ((Guests) porch).modA$guests();
	}

	private static int total() {
		return ((Guests) oldPorch).modA$total();
	}

	private static List<String> hooks(String mod) {
		return HookRegistry.of(mod).stream().map(hook -> hook.target() + ' ' + hook.method()).sorted().toList();
	}

	private static void porchWithout(String mod, String wrapped, String called, String redirected, String title) {
		Gates.set(mod, false);
		try {
			assertEquals(wrapped, oldPorch.wrapped("x"));
			assertEquals(called, oldPorch.called("x"));
			assertEquals(redirected, oldPorch.redirected("x"));
			assertEquals(title, oldPorch.title());
		} finally {
			Gates.set(mod, true);
		}
	}

	/** Like after a normal start: the mods from the start are not lost, and the new one gets into places they have changed. */
	@Order(3)
	@Test
	void findsPlacesThatOtherModsHaveChanged() {
		assertEquals("[{wrapped x2}]", oldPorch.wrapped("x"));
		assertEquals("(<called x>)", oldPorch.called("x"));
		assertEquals("(no x)", oldPorch.redirected("x"));
		assertEquals("a porch c", oldPorch.title());
		porchWithout("mod-c", "{wrapped x}", "<called x>", "no x", "a porch");
		// with a whole method of mod A everything inside it pauses, too
		porchWithout("mod-a", "[wrapped x3]", "(called x)", "(redirected x)", "the porch");
	}

	@Order(3)
	@Test
	void oldModsKeepWhatTheyHaveStored() {
		assertEquals(14, guests(oldPorch));
		assertEquals(101, total());
		assertEquals(5 + 51 + 501, oldPorch.lamps());
		assertEquals(15, guests(oldPorch));
		assertEquals(102, total());
		Porch porch = new Porch();
		assertEquals(13, guests(porch));
		assertEquals(4 + 51 + 502, porch.lamps());
		assertEquals(List.of("made"), porch.log);
	}

	@Order(4)
	@Test
	void canBeSwitchedOff() {
		Room room = new Room(4);
		Gates.set("mod-c", false);
		try {
			assertEquals("room", room.describe());
			assertEquals(3, room.windows(3));
			assertEquals(2.5, room.height());
			assertEquals(30, room.price(3));
			assertEquals(1, room.doors());
			assertEquals("exit", room.sign());
			assertEquals(16, oldGame.armor());
			room.put("nothing");
			assertEquals(List.of("nothing"), room.sorted());
		} finally {
			Gates.set("mod-c", true);
		}
		assertEquals("room of body, counting 5, start", room.describe());
	}

	@Order(5)
	@Test
	void nextModJoins() throws Exception {
		Supplier<Integer> bound = ModC.bound(old);
		int before = bound.get();
		join("mod-d.mixins.json", "mod-d", D);

		assertEquals(before + 10000, ModC.count(old));
		assertEquals("room of body, counting " + (before + 10000) + ", start + d90", old.describe());
		assertEquals(40, ModD.depth(old));
		assertEquals(41, ModD.depth(old));
		assertEquals(40, ModD.depth(new Room()));
		assertEquals(-1, ModD.depth(oldCellar));
		assertEquals(5 + 52 + 503 + 7000, oldPorch.lamps());
		assertEquals(16, guests(oldPorch));
		assertEquals(104, total());
		assertEquals(4 + 51 + 504 + 7000, new Porch().lamps());
		assertEquals(List.of("fresh", "made with 2"), ModC.notes(new Room(2)));
		assertTrue(old.sign().startsWith("way out "), old.sign());
		assertFalse(old.sign().contains("90"), old.sign());
		assertEquals(5.0, old.height());
	}

	@Order(6)
	@Test
	void everyHookOfTheNextModWorks() {
		Room room = new Room(4);
		room.put("a_");
		room.put("forbidden");
		assertEquals(List.of("a6", "added", "a_*4"), room.sorted());
		assertEquals("deep red!red!", room.paint("red"));
		assertEquals("deeper red!red!", new Cellar().paint("red"));
		Gates.set("mod-d", false);
		try {
			room.put("forbidden");
			assertTrue(room.sorted().contains("forbidden6"), room.sorted()::toString);
			assertEquals("red!", room.paint("red"));
		} finally {
			Gates.set("mod-d", true);
		}
	}

	@Order(6)
	@Test
	void theNextModAlsoFindsChangedPlaces() {
		assertEquals("[{ddwrapped x4}]", oldPorch.wrapped("x"));
		assertEquals("(<dcalled x>)", oldPorch.called("x"));
		assertEquals("(no x)", oldPorch.redirected("x"));
		assertEquals("a porch c", oldPorch.title());
		porchWithout("mod-d", "[{wrapped x5}]", "(<called x>)", "(no x)", "a porch c");
		porchWithout("mod-c", "{ddwrapped x}", "<dcalled x>", "no x", "a porch");
		porchWithout("mod-a", "[ddwrapped x6]", "(dcalled x)", "(redirected x)", "the porch");
	}

	@Order(6)
	@Test
	void aFileCannotJoinTwice() {
		assertThrows(NotLiveException.class, () -> join("mod-d.mixins.json", "mod-d", D));
		assertEquals(5.0, old.height());
	}

	private static void weights(int body, int room, int cellar) {
		assertEquals(List.of(body, body, room, room, cellar), Stream.of(new Body(), new Item("item"), old, new Room(), oldCellar).map(Body::weight).toList());
	}

	/** Java sends these calls to the parent, which was there before the mod. */
	@Order(7)
	@Test
	void givesAClassItsOwnVersionOfAnInheritedMethod() throws Exception {
		Shed shed = new Shed();
		Named hut = new Hut();
		join("heir-c.mixins.json", "heir-c", C);
		weights(1, 51, 51);
		assertEquals("none but a shed", ((Named) shed).label());
		assertEquals("none but a shed", shed.label());
		assertEquals("hut, none but a shed", hut.label());
		assertEquals("labelled", oldGame.label());
		assertEquals(1, shed.empty());

		Gates.set("heir-c", false);
		try {
			weights(1, 1, 1);
			assertEquals("hut, none", hut.label());
		} finally {
			Gates.set("heir-c", true);
		}
	}

	@Order(8)
	@Test
	void anotherModBuildsOnThatVersion() throws Exception {
		join("heir-d.mixins.json", "heir-d", D);
		weights(1, 51, 151);
		Gates.set("heir-c", false);
		try {
			weights(1, 1, 101);
		} finally {
			Gates.set("heir-c", true);
		}
	}

	/** The game itself does not start its class again, so what a mod does there has to happen on its own. */
	@Order(9)
	@Test
	void addsToAListAlthoughItsClassHasStarted() throws Exception {
		Gates.set("menu-c", false); // like all mods until they have started
		join("menu-c.mixins.json", "menu-c", C);
		assertEquals(List.of("soup", "cake"), Menu.dishes());
		assertEquals(11, Menu.limit());
		Gates.set("menu-c", true);
		assertEquals(1100, Menu.limit());
		assertEquals("room", Room.kind());
		assertEquals("c menu, fresh, cheap", Menu.texts());
		assertEquals("salt", Menu.spice());

		join("menu-d.mixins.json", "menu-d", D);
		assertEquals(List.of("soup", "cake", "tea"), Menu.dishes());
		assertEquals(1100, Menu.limit());
		assertEquals("soup", Menu.first());
		assertEquals("c menu, d fresh, very cheap", Menu.texts());
		assertEquals("much salt", Menu.spice());
		assertEquals(List.of(), LateMods.skipped("menu-d"));
	}

	/** Lithium and MaLiLib, that many others need, would ask for a restart because of one mixin that changes nothing any more. */
	@Test
	void leavesOutMixinsThatChangeNothingAnyMore() {
		assertTrue(LateStart.isOver("net.caffeinemc.mods.lithium.mixin.math.sine_lut.MthMixin"));
		assertTrue(LateStart.isOver("fi.dy.masa.malilib.mixin.test.MixinSharedConstants"));
		assertFalse(LateStart.isOver("net.caffeinemc.mods.lithium.mixin.math.fast_util.MthMixin"));
	}

	/** The game creates some objects only once, so what a mod does then has to happen to those that are there. */
	@Order(10)
	@Test
	void finishesObjectsThatAreThereAlready() throws Exception {
		Gates.set("once-c", false);
		join("once-c.mixins.json", "once-c", C);
		BitSet gates = new BitSet();
		gates.set(Gates.gateOf("once-c"));
		assertTrue(LateObjects.isWaiting(Desk.class, gates));
		assertEquals(List.of("main3"), oldLobby.log);
		Gates.set("once-c", true);
		LateObjects.run(new BitSet());
		assertEquals(List.of("main3"), oldLobby.log, "that was another mod");

		IllegalStateException problem = assertThrows(IllegalStateException.class, () -> LateObjects.run(gates));
		assertTrue(problem.getMessage().contains("broken <init>"), problem.getMessage());
		assertEquals(List.of("oak", "desk"), oldLobby.desk.log);
		assertEquals(6, oldLobby.desk.drawers);
		assertEquals(List.of("main3", "ready 8 [oak, desk]"), oldLobby.log);
		assertEquals(8, oldLobby.chairs);
		assertEquals(List.of("Lobby.named", "Lobby.sized"), LateMods.skipped("once-c"), "those had to be there at the start");
		assertFalse(LateObjects.isWaiting(Desk.class, gates));
		LateObjects.run(gates);
		assertEquals(2, oldLobby.log.size(), "only once");
		assertEquals(List.of("elm", "desk"), new Desk("elm").log);
	}

	/** One of these objects creates another one, and each hook can need what the one before has made. */
	@Order(10)
	@Test
	void finishesThemInTheOrderOfTheGame() throws Exception {
		join("castle-c.mixins.json", "castle-c", C);
		BitSet gates = new BitSet();
		gates.set(Gates.gateOf("castle-c"));
		assertEquals(List.of("walls", "tower", "flag", "bridge"), Castle.LOG);
		LateObjects.run(gates);
		assertEquals(List.of("c plans", "c builds", "c salutes", "c is done", "c lowers"), Castle.LOG.subList(4, Castle.LOG.size()), "nobody knows the chains any more");
		assertEquals(Set.of("Bridge.loweredWith", "Castle.higher", "Castle.onlyOneFlag"), Set.copyOf(LateMods.skipped("castle-c")));
	}

	@Order(11)
	@Test
	void innerClassesReachTheirClass() throws Exception {
		Room room = new Room(4);
		join("inner-c.mixins.json", "mod-c", C);
		// the other mod puts its own words around what this one makes
		assertEquals("deep red!:added57x4red!:added57x4", room.paint("red"));
		assertEquals("deep red!:added67x4red!:added67x4", room.paint("red"));
		assertEquals("deep red!:added57x4red!:added57x4", new Room(4).paint("red"));
	}

	@Order(12)
	@Test
	void addsMethodsOfKindsThatOnlyJavaTreatsSpecially() throws Exception {
		Hammer hammer = new Hammer();
		Tool tool = hammer;
		assertEquals("grip", tool.grip());
		assertEquals(1, tool.count());
		assertEquals("use", tool.use());
		assertEquals("swing", hammer.swing());
		join("kinds-c.mixins.json", "mod-c", C);
		assertEquals("soft grip", tool.grip());
		assertEquals(102, tool.count());
		assertEquals("use of iron", tool.use());
		assertEquals("hammer", tool.label());
		assertEquals("T", tool.shape());
		assertEquals("swing true true true false", hammer.swing());
	}

	@Order(13)
	@Test
	void givesObjectsAnInterfaceThatLoadedCodeLooksFor() throws Exception {
		Farmer farmer = new Farmer();
		Moss moss = new Moss();
		moss.height = 7;
		assertEquals("stone", farmer.look(moss));
		assertEquals("plant true", farmer.look(new Wheat()));
		join("ducks-c.mixins.json", "mod-c", C);
		assertEquals("plant false brown brown 7 true true false brown true false null", farmer.look(moss));
		assertEquals("plant true", farmer.look(new Wheat()));
		assertEquals("stone", farmer.look("rock"));
	}

	/** The class has started long ago. Only what the mod changes there runs once more, and all code sees the new values. */
	@Order(14)
	@Test
	void changesHowAClassHasStarted() throws Exception {
		Kitchen.Heat low = Kitchen.Heat.valueOf("LOW");
		Kitchen.Pan pan = Kitchen.pan();
		int cold = 0;
		for (int i = 0; i < 30_000; i++) cold += Kitchen.heat();
		assertEquals(30_000 * 4300, cold);
		assertEquals("hot", Kitchen.warm(Kitchen.Heat.HIGH));
		Kitchen.enter();
		Kitchen.shelf().put("sugar", 2);
		assertEquals(List.of("knife"), Kitchen.log());
		String knife = Kitchen.knife();
		Map<String, Integer> shelf = Kitchen.shelf();
		Map<Object, Object> replaced = new IdentityHashMap<>();
		LateMods.whenReplaced(replaced::put);

		Gates.set("start-c", false);
		join("start-c.mixins.json", "start-c", C);
		assertEquals("sharp big knife", Kitchen.knife());
		assertEquals("anna and ben and cleo", Kitchen.cook());
		assertEquals("smells like fresh bread", Kitchen.smell());
		assertEquals(6300, Kitchen.heat(), "compiled code still has the old value");
		assertEquals(2, Kitchen.guests(), "the game had counted on");
		assertEquals("LinkedHashMap{flour=12, sugar=2}", Kitchen.shelf().getClass().getSimpleName() + new TreeMap<>(Kitchen.shelf()));
		assertEquals(List.of("knife", "first", "big knife", "between", "note sharp big knife"), Kitchen.log());
		assertSame(Kitchen.knife(), replaced.get(knife), "who has the old one under a name can change it");
		assertSame(Kitchen.shelf(), replaced.get(shelf));

		assertSame(low, Kitchen.Heat.LOW);
		assertEquals("[LOW, HIGH, FULL]", Arrays.toString(Kitchen.Heat.values()));
		Kitchen.Heat full = Kitchen.Heat.valueOf("FULL");
		assertEquals(3, EnumSet.allOf(Kitchen.Heat.class).size());
		assertEquals("something else", Kitchen.warm(full));

		BitSet gates = new BitSet();
		gates.set(Gates.gateOf("start-c"));
		ModC.greeting = " hello ";
		Gates.set("start-c", true);
		LateObjects.run(gates);
		assertEquals("hello", Kitchen.log().get(5));
		assertEquals(6, Kitchen.log().size(), "each hook only once");
		assertEquals(List.of("Kitchen.neverWorks", "Kitchen.Heat.renamed", "Kitchen.guests").stream().sorted().toList(), LateMods.skipped("start-c").stream().sorted().toList());

		for (int i = 0; i < 30_000; i++) Kitchen.heat();
		Resizable.resize(pan, 7);
		assertEquals(6700, Kitchen.heat(), "compiled code still has the old size");
	}

	/** Who has such a value under a name also hears of it when the mod cannot join after all. */
	@Order(15)
	@Test
	void takesNewValuesBack() throws Throwable {
		List<String> told = new ArrayList<>();
		LateMods.whenReplaced((old, next) -> told.add(old + " > " + next));
		MethodHandle again = Finals.again(Kitchen.class, "KNIFE", String.class);
		Finals.hold();
		again.invokeExact("blunt knife");
		Finals.undo();
		assertEquals("sharp big knife", Kitchen.knife());
		assertEquals(List.of("sharp big knife > blunt knife", "blunt knife > sharp big knife"), told);
	}

	/** A world that is open when a mod joins goes on for hours, and the mod has to know it too. */
	@Order(15)
	@Test
	void tellsWhoCameBeforeTheMod() throws Exception {
		Guest guest = new Guest(1);
		Guest other = new Guest(2);
		Tourist tourist = new Tourist();
		LateObjects.knowPassing(Guest.class, Tourist.class);
		join("guest-c.mixins.json", "guest-c", C);
		BitSet gates = new BitSet();
		gates.set(Gates.gateOf("guest-c"));
		assertTrue(LateObjects.isWaiting(Guest.class, gates));
		LateObjects.run(gates);
		assertEquals(List.of("1 nights"), guest.log, "this is only for objects that are there for good");
		Consumer<Object> missed = LateObjects.missed(gates);
		missed.accept(oldLobby);
		missed.accept(guest);
		assertEquals(List.of("1 nights", "greeted"), guest.log);
		missed.accept(tourist);
		assertEquals("happy tourist", tourist.tell());
		LateObjects.missed(gates).accept(other);
		assertEquals(List.of("2 nights"), other.log, "only the first one gets them");
		assertEquals(List.of("3 nights", "greeted", "pays 15"), new Guest(3).log);
	}

	/** Many mods prepare themselves when a world opens, and one that joins later has missed it. */
	@Order(20)
	@Test
	void catchesUpWithAnOpenWorld() throws Exception {
		Stage stage = new Stage();
		Room room = new Room(4);
		stage.open(room);
		stage.log.clear();
		MissedOpening.know(Stage.class, Room.class, Room.class);
		MissedOpening.knowOwn(Stage.class, "build");
		join("open-c.mixins.json", "open-c", C);
		BitSet gates = new BitSet();
		gates.set(Gates.gateOf("open-c"));
		MissedOpening missed = MissedOpening.of(gates);
		stage.room = null;
		missed.run(stage, room, () -> stage.room = room);
		assertEquals(List.of("asked true", "ready true true", "lit true", "opened", "planned", "built"), stage.log, "in the order of the game");
		stage.log.clear();
		MissedOpening.of(gates).run(stage, room, () -> { });
		assertEquals(List.of(), stage.log, "only once");
		stage.room = null;
		stage.open(room);
		assertEquals(List.of("asked true", "allowed", "prepares", "ready true true", "lights", "lit true", "opened"), stage.log);
		stage.log.clear();
		stage.build();
		assertEquals(List.of("planned", "builds", "built"), stage.log);
	}

	/** Java only knows the methods that an interface had when the game loaded it. */
	@Order(11)
	@Test
	void hooksIntoAnInterface() throws Exception {
		Street street = new Street();
		Alley alley = new Alley();
		assertEquals("street 1", street.sign());
		assertEquals("alley 1", alley.sign());
		join("road-c.mixins.json", "road-c", C);
		assertEquals("street 1, wide", street.sign());
		assertEquals("alley 1, narrow", alley.sign());
		Gates.set("road-c", false);
		try {
			assertEquals("street 1", street.sign());
		} finally {
			Gates.set("road-c", true);
		}
	}

	/** Java does not keep the order of the methods in the file. */
	@Order(16)
	@Test
	void aNameAloneMeansTheFirstMethod() throws Exception {
		Bell bell = new Bell();
		assertEquals("ding a ding 2", bell.apply("a", 2));
		join("name-c.mixins.json", "name-c", C);
		assertEquals("ding a! ding 2", bell.apply("a", 2));
	}

	/** Many mods keep something for every entity or chunk, and those of an open world are older than the mod. */
	@Order(17)
	@Test
	void fillsItsFieldsForOldObjects() throws Exception {
		Plant fern = new Plant("fern");
		Plant ivy = new Plant("ivy");
		Weed weed = new Weed();
		join("fill-c.mixins.json", "fill-c", C);
		assertEquals("rosemary, 2, pot 1, mary, null", new Plant("rosemary").describe());
		assertEquals("fern, 1, pot 2, , null", fern.describe());
		assertEquals("fern, 1, pot 2, , null", fern.describe(), "only once");
		assertEquals("ivy", ivy.describe(), "the name is too short for the mod, so there is no label");
		assertEquals("3 seeds, 1, pot 4, eds, sown", new Plant(3).describe());
		assertEquals("grass, 2, pot 6, s, null", new Plant().describe());
		assertEquals("soil", new Plant(3).ground());
		assertEquals("soil", fern.ground(), "the mod has one hook for each constructor, and all do the same");
		assertEquals("take a hoe", Weed.advice(), "a static method is asked before anybody looks at the old object");
		assertEquals(3, weed.height());
	}

	/** The constructor of the child puts it into a field of the parent. */
	@Order(17)
	@Test
	void findsWhatAParentHasKept() throws Exception {
		Teapot old = new Teapot("mint");
		join("tea-c.mixins.json", "tea-c", C);
		assertEquals("a pot of mint, MINT", old.describe());
		assertEquals("a pot of sage, SAGE", new Teapot("sage").describe());
	}

	/** The mixin is an enum, and a file of the mod says which constants it has. */
	@Order(17)
	@Test
	void givesAnEnumNewConstants() throws Exception {
		Taste sweet = Taste.valueOf("SWEET");
		assertEquals("like a lemon", Taste.tell(Taste.SOUR));
		assertEquals("It adds a value to Taste, which only works at the start", assertThrows(NotLiveException.class, () -> joinTaste("HOT")).getMessage());
		assertEquals("[SWEET, SOUR]", Arrays.toString(Taste.values()));

		joinTaste("BITTER");
		assertEquals("[SWEET, SOUR, BITTER, SALTY]", Arrays.toString(Taste.values()));
		assertSame(sweet, Taste.SWEET);
		assertSame(sweet, Taste.values()[0]);
		Taste salty = Taste.valueOf("SALTY");
		assertSame(salty, Taste.values()[3]);
		assertEquals(3, salty.ordinal());
		assertEquals(2, salty.sugar());
		assertEquals(4, EnumSet.allOf(Taste.class).size());
		assertEquals("like something else", Taste.tell(salty));
	}

	private static void joinTaste(String constant) throws NotLiveException {
		AlwaysOn.MODS.joins("taste-c");
		LateTweaks tweaks = new LateTweaks();
		String names = FabricLauncherBase.getLauncher().getMappingConfiguration().getRuntimeNamespace();
		tweaks.read(("classTweaker\tv2\t" + names + "\nextend-enum mini/game/Taste " + constant).getBytes(StandardCharsets.UTF_8), names);
		LateMods.join(List.of(new MixinFile("taste-c.mixins.json", "taste-c", FabricUtil.COMPATIBILITY_LATEST)), C, tweaks);
	}

	/** What a constructor got is gone if the object has not kept it. Then only the hooks that need it are off. */
	@Order(18)
	@Test
	void leavesOutWhatOldObjectsCannotHave() throws Exception {
		Kettle old = new Kettle(List.of("ann"), "red", 3);
		Kettle painted = new Kettle(List.of("ann"), "red", 3);
		painted.paint("blue");
		assertFalse(Stove.isOn(old));
		join("lack-c.mixins.json", "lack-c", C);
		assertTrue(Stove.isOn(old));
		assertEquals(2, old.pour());
		assertEquals("red kettle, red 3 red, 0, old", old.describe());
		assertEquals("blue kettle, blue 3 blue, 0, old", painted.describe());
		old.repair(List.of("ben"));
		assertEquals(3, old.pour());
		assertEquals("red kettle by ben, red 3 red, 1", old.describe());

		Kettle next = new Kettle(List.of(" "), "red", 5);
		assertEquals(0, next.pour());
		assertEquals("red kettle by , red 5 red, 1", next.describe());
	}

	/** What one mod has made of a class is in the way of the next one, but in a new one there is room for both. */
	@Order(19)
	@Test
	void fitsNextToOtherModsOnlyInANewClass() throws Exception {
		BookShelf shelf = new BookShelf("book");
		join("fit-c.mixins.json", "fit-c", C);
		assertEquals("book c", shelf.top());
		assertEquals("book c", ((Shelf<?>) shelf).top());

		int guests = guests(oldPorch);
		int lamps = oldPorch.lamps();
		join("fit-d.mixins.json", "fit-d", D);
		assertEquals(lamps + 2, oldPorch.lamps(), "one more guest and one more in total");
		assertEquals(guests + 2, guests(oldPorch), "all three mods have a field and two a method with the same name");
		assertEquals("book d", shelf.top());
		assertEquals("book d", ((Shelf<?>) shelf).top());
		assertEquals("(<dx fits>)", oldPorch.called("x"));
		Gates.set("fit-d", false);
		try {
			assertEquals("book", ((Shelf<?>) shelf).top());
			assertEquals("(<dcalled x>)", oldPorch.called("x"));
		} finally {
			Gates.set("fit-d", true);
		}
	}

	/** Two mods, one after the other, that bring values for the same enum. The second one also says so in its class tweaker. */
	@Order(20)
	@Test
	void addsValuesToAnEnum() throws Exception {
		LateObjects.knowWorker(Finder.class);
		Finder<Spice> finder = Spice.FINDER;
		Spice salt = Spice.SALT;
		assertEquals(2, Spice.count());
		assertEquals("salty", salt.taste());
		join("value-c.mixins.json", "value-c", C);
		Spice chili = Spice.valueOf("CHILI");
		assertEquals(List.of(salt, Spice.PEPPER, chili), List.of(Spice.values()));
		assertEquals(2, chili.ordinal());
		assertEquals(9, chili.heat());
		assertEquals("strange", chili.taste());
		assertEquals(3, Spice.count());
		assertSame(chili, Spice.find("CHILI"));
		assertSame(chili, finder.find("CHILI"), "others have kept the old one");

		String file = "classTweaker\tv2\tofficial\nextend-enum\tmini/game/Spice\t";
		LateTweaks wrong = new LateTweaks();
		wrong.read((file + "GARLIC\n").getBytes(), "official");
		NotLiveException problem = assertThrows(NotLiveException.class, () -> LateMods.join(valuesOfD(), D, wrong));
		assertTrue(problem.getMessage().contains("adds a value"), problem.getMessage());
		assertEquals(3, Spice.values().length);

		LateTweaks right = new LateTweaks();
		right.read((file + "MINT\n").getBytes(), "official");
		LateMods.join(valuesOfD(), D, right);
		assertSame(chili, Spice.valueOf("CHILI"));
		assertEquals("[SALT, PEPPER, CHILI, MINT, CURRY]", List.of(Spice.values()).toString());
		assertEquals(4, Spice.valueOf("CURRY").ordinal());
		assertEquals(5, Spice.find("CURRY").heat());
		assertEquals(5, Spice.count());
		assertSame(salt, Spice.find("SALT"));
	}

	/** Such a value is only in the hidden method that lists all of them. The file of the mod is for an early part of the start. */
	@Order(24)
	@Test
	void addsAValueToAnEnumThroughAPlugin() throws Exception {
		assertEquals("[SOUP, PASTA]", List.of(Dish.values()).toString());
		join("dish-c.mixins.json", "dish-c", C);
		assertEquals(2, Dish.valueOf("CAKE").ordinal());
		assertEquals(3, Dish.values().length);
		assertTrue(List.of(Dish.values()).contains(Dish.valueOf("CAKE")));
	}

	private static List<MixinFile> valuesOfD() {
		AlwaysOn.MODS.joins("value-d");
		return List.of(new MixinFile("value-d.mixins.json", "value-d", FabricUtil.COMPATIBILITY_LATEST));
	}

	/** Java cannot learn to look for them, but the game asks in its own code. */
	@Order(21)
	@Test
	void hasFasterVersionsOfWhatJavaBrings() throws Exception {
		Sack sack = new Sack("bread", "salt", "rope");
		assertEquals("[bread, salt, rope]", sack.label());
		assertTrue(sack.drop("rope"));
		join("quick-c.mixins.json", "quick-c", C);
		assertEquals("sack of 2", sack.label());
		assertTrue(sack.drop("salt"));
		assertEquals("[bread, quick]", String.valueOf((Object) sack));
		Gates.set("quick-c", false);
		try {
			assertEquals("[bread, quick]", sack.label());
			assertTrue(sack.drop("quick"));
			assertEquals("[bread]", sack.label());
		} finally {
			Gates.set("quick-c", true);
		}
	}

	/** What such a mod empties is kept, and the game has it whenever the mod is off. */
	@Order(22)
	@Test
	void givesBackWhatAModTakesAway() throws Exception {
		Lamp old = new Lamp();
		join("take-c.mixins.json", "take-c", C);
		assertFalse(HookRegistry.isStuck("take-c"));
		assertTrue(HookRegistry.keepsWorld("take-c"));
		assertFalse(HookRegistry.keepsWorld("quick-c"));
		Lamp lamp = new Lamp();
		assertEquals("electric", old.shine());
		assertEquals("electric", lamp.shine());
		assertTrue(old.isFull());
		assertFalse(lamp.isFull());

		Gates.set("take-c", false);
		assertEquals("oil wick 3", old.shine());
		assertEquals("oil wick 3", lamp.shine());
		Lamp next = new Lamp();
		assertEquals("oil wick 3", next.shine());

		Gates.set("take-c", true);
		assertEquals("electric", next.shine());
		assertTrue(next.isFull());
		assertFalse(lamp.isFull());
	}

	/** Each of these places looks like it was not for a mod that comes late. */
	@Order(23)
	@Test
	void joinsWherePlacesAreTakenHiddenOrOpen() throws Exception {
		String before = oldPorch.redirected("x");
		join("own-c.mixins.json", "own-c", C);
		assertEquals(before, oldPorch.redirected("x"));
		assertEquals("salty S01", Spice.SALT.taste());
		assertEquals("2 cups", Tap.pour(2));
		Gates.set("own-c", false);
		try {
			assertEquals("salty", Spice.SALT.taste());
			assertEquals("2 cups", Tap.pour(2));
		} finally {
			Gates.set("own-c", true);
		}
	}

	/** Mixin writes the call when somebody uses it for the first time, and until then another mod can have changed the class. */
	@Order(24)
	@Test
	void callsAStaticMethodAfterAnotherModCame() throws Exception {
		Bank bank = new Bank();
		assertEquals("open 2", bank.open());
		join("bank-c.mixins.json", "bank-c", C);
		join("guard-c.mixins.json", "guard-c", C);
		assertEquals("open 2, guarded", bank.open());
		assertEquals(6, ModC.doubled(3));
	}

	/** The class of the first mod had to change to reach what that mod adds, but the second mod knows it from its jar. */
	@Order(25)
	@Test
	void hooksIntoAModThatCameLateItself() throws Exception {
		String before = Painter.sign(old);
		assertTrue(before.startsWith("marked"));
		assertEquals("plain", Painter.sign("text"));
		join("paint-d.mixins.json", "paint-d", D);
		assertEquals(before + " by d", Painter.sign(old));
		assertEquals("plain", Painter.sign("text"));
		Gates.set("paint-d", false);
		try {
			assertEquals(before, Painter.sign(old));
		} finally {
			Gates.set("paint-d", true);
		}
	}
}
