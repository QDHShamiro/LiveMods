package dev.qdhshamiro.livemods.engine.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;
import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import mini.game.Listener;
import fuzs.puzzleslib.fabric.api.event.v1.FabricLifecycleEvents;
import mod.a.ModA;
import mod.b.ModB;
import mod.p.ModP;

class LibrariesTest {
	private static final String A = "mod-a";
	private static final String B = "mod-b";
	private static final List<String> LOG = new ArrayList<>();
	private static final Event<Listener> EVENT = event();
	private static final Event<Listener> STARTED = event();

	private static final String LIBRARY = Library.class.getName() + "#INSTANCE";
	private static final String FAIR = Fair.class.getName() + "#";
	private static final Libraries TESTED = new Libraries(List.of(
			new Libraries.Library(List.of(LIBRARY, "not.There#INSTANCE", LIBRARY + ".notThere"), LIBRARY + ".update", List.of(LIBRARY + ".starters.run", LIBRARY + ".gone.run"), null, null, null, null, null, null, null),
			new Libraries.Library(null, null, null, List.of(LibrariesTest.class.getName() + "#STARTED"), List.of(Names.class.getName() + "#INSTANCE.closed.close", "mod.p.ModP$Names#INSTANCE.closed.close"),
					List.of(Settings.class.getName() + "#INSTANCE.all.read"), null, null, null, null),
			new Libraries.Library(null, null, null, null, List.of(FAIR + "closed"), null, Map.of(FAIR + "finished", FAIR + "prices " + FAIR + "offers"),
					List.of(new Libraries.Again("main", FAIR + "open", false, FAIR + "STANDS", false), new Libraries.Again("main", "not.There#open", false, null, false)),
					List.of(new Libraries.Services(Market.class.getName() + "#FOUND", "forget", Market.class.getName()), new Libraries.Services("not.There#FOUND", "forget", "not.There")),
					List.of(new Libraries.Plugins("not_there", "not.There#", List.of("first"))))), () -> LOG);

	/** Keeps its callbacks like MaLiLib. */
	static final class Library {
		static final Library INSTANCE = new Library();
		private final List<Listener> listeners = new ArrayList<>();
		private final List<String> names = new ArrayList<>(List.of("not from a mod"));
		private final Map<String, Runnable> starters = new LinkedHashMap<>();
		private int updates;

		public void update() {
			updates++;
		}

		private List<String> heard() {
			List<String> log = new ArrayList<>();
			listeners.forEach(listener -> listener.hear(log));
			return log;
		}
	}

	/** Mods only write into it at the start of the game, as with XaeroLib. */
	public static final class Names {
		static final Names INSTANCE = new Names();
		private final List<String> all = new ArrayList<>();
		private boolean closed;

		/** How a mod starts. */
		public static void start() {
			INSTANCE.add("late");
		}

		private void add(String name) {
			if (closed) throw new IllegalStateException("too late for " + name);
			all.add(name);
		}

		public void close() {
			closed = true;
		}
	}

	/** Reads the settings of all mods once at the start of the game, as with Iceberg. */
	public static final class Settings {
		static final Settings INSTANCE = new Settings();
		private final Map<String, Object> all = new LinkedHashMap<>(Map.of("early", new StringBuilder("early")));
		private final List<String> read = new ArrayList<>();

		/** How a mod starts. */
		public static void start() {
			INSTANCE.all.put("late", new StringBuilder("late"));
		}

		/** How a mod without settings starts. */
		public static void startWithout() {
		}

		public void read(StringBuilder one, Path folder) {
			read.add(one + " in " + folder.getFileName());
		}
	}

	/** Goes once through what all mods have brought, as with GlitchCore. */
	public static final class Fair {
		private static final Map<String, String[]> STANDS = new LinkedHashMap<>(Map.of("fruit", new String[] {"apple"}, "tea", new String[] {"green"}));
		private static final List<String> OPENED = new ArrayList<>();
		private static Map<String, List<String>> prices = Map.of("apple", List.of("one"));
		private static Map<String, String> offers = Map.of("apple", "cheap");
		private static boolean finished = true;
		private static boolean closed = true;

		/** How a mod starts. */
		public static void start() {
			if (closed) throw new IllegalStateException("too late");
			STANDS.put("fruit", new String[] {STANDS.get("fruit")[0], "pear"});
			STANDS.put("fish", new String[] {"cod"});
			prices.get("apple").add("two");
			offers.put("fish", "fresh");
		}

		private static void open() {
			STANDS.forEach((name, goods) -> OPENED.add(name + Arrays.toString(goods)));
		}
	}

	/** Looks once into the jars of all mods, as with Bookshelf. */
	public static final class Market {
		static final Finder FOUND = new Finder();
		private static final List<Object> SOLD = new ArrayList<>();

		Market(Object goods) {
			SOLD.add(goods);
		}

		/** How a mod starts. */
		public static void start() {
			Finder.there = List.of("early", 7);
		}
	}

	public static final class Finder implements java.util.function.Supplier<List<Object>> {
		private static List<Object> there = List.of("early");
		private List<Object> found;

		@Override
		public List<Object> get() {
			if (found == null) found = there;
			return found;
		}

		public void forget() {
			found = null;
		}
	}

	@BeforeAll
	static void addsParts() {
		assertNull(LiveEngine.problem());
		SwitchBoard.add(TESTED);
		SwitchBoard.add(new Libraries(() -> null)); // the real files, without the libraries
	}

	@BeforeEach
	void forgets() {
		Library.INSTANCE.listeners.clear();
		Library.INSTANCE.updates = 0;
		LOG.clear();
	}

	@AfterEach
	void allOn() {
		set(A, true);
		set(B, true);
	}

	@Test
	void callbacksComeBackInOrder() throws ReflectiveOperationException {
		Library library = Library.INSTANCE;
		library.listeners.addAll(List.of(ModA.listener("a1"), ModB.listener("b1"), ModA.listener("a2"), ModB.listener("b2")));
		for (int round = 0; round < 20; round++) {
			assertEquals(List.of("a1", "b1", "a2", "b2"), library.heard());
			set(A, false);
			assertEquals(List.of("b1", "b2"), library.heard());
			set(B, false);
			assertEquals(List.of(), library.heard());
			set(A, true);
			assertEquals(List.of("a1", "a2"), library.heard());
			set(B, true);
		}
		assertEquals(80, library.updates);
		assertEquals(2, TESTED.callbacks(Gates.gateOf(A)));
		set(A, false);
		assertEquals(0, TESTED.callbacks(Gates.gateOf(A)));
		assertEquals(List.of("not from a mod"), library.names);
	}

	@Test
	void othersGoOnRegistering() {
		Library library = Library.INSTANCE;
		Listener leaving = ModB.listener("b1");
		library.listeners.addAll(List.of(ModA.listener("a1"), leaving, ModB.listener("b2")));
		set(A, false);
		library.listeners.remove(leaving);
		library.listeners.add(ModB.listener("b3"));
		set(A, true);
		assertEquals(List.of("a1", "b2", "b3"), library.heard());
	}

	/** The server may be going through the list at this moment. */
	@Test
	void aRunningLoopIsNotDisturbed() {
		Library library = Library.INSTANCE;
		library.listeners.addAll(List.of(ModB.listener("b1"), ModA.listener("a1"), ModB.listener("b2")));
		List<String> log = new ArrayList<>();
		for (Listener listener : library.listeners) {
			listener.hear(log);
			set(A, false);
		}
		assertEquals(List.of("b1", "a1", "b2"), log);
		assertEquals(List.of("b1", "b2"), library.heard());
	}

	@Test
	void eventsOfArchitectury() {
		EVENT.register(ModA.listener("a1"));
		assertEquals(List.of("a1"), heard(EVENT));
		set(A, false);
		assertEquals(List.of(), heard(EVENT));
		EVENT.register(ModB.listener("b1"));
		assertEquals(List.of("b1"), heard(EVENT));
		set(A, true);
		assertEquals(List.of("a1", "b1"), heard(EVENT));
		set(B, false);
		assertEquals(List.of("a1"), heard(EVENT));
		set(B, true);
		assertEquals(List.of("a1", "b1"), heard(EVENT));
	}

	/** Mod A came while the game was running, mod B was there from the start. */
	@Test
	void newModsHearAboutTheStart() {
		Library.INSTANCE.starters.put("a", ModA.worker(() -> LOG.add("a starts")));
		Library.INSTANCE.starters.put("b", () -> LOG.add("b starts"));
		STARTED.register(ModA.listener("a started"));
		STARTED.register(ModB.listener("b started"));
		FabricLifecycleEvents.LOAD_COMPLETE.register(ModA.worker(() -> LOG.add("a knows from Puzzles Lib")));
		assertEquals(List.of(), SwitchBoard.joined(Set.of(A)));
		assertEquals(List.of("a starts", "a started", "a knows from Puzzles Lib"), LOG);
	}

	@Test
	void closedListsOpenForNewMods(@TempDir(cleanup = CleanupMode.NEVER) Path game) throws Exception {
		Names names = Names.INSTANCE;
		names.close();
		join(game, "late-name", Names.class.getName() + "::start");
		assertEquals(List.of("late"), names.all);
		assertThrows(IllegalStateException.class, () -> names.add("later"));
	}

	@Test
	void settingsOfNewModsAreRead(@TempDir(cleanup = CleanupMode.NEVER) Path game) throws Exception {
		join(game, "late-setting", Settings.class.getName() + "::start");
		assertEquals(List.of("late in config"), Settings.INSTANCE.read);
		join(game, "without-settings", Settings.class.getName() + "::startWithout");
		assertEquals(List.of("late in config"), Settings.INSTANCE.read);
	}

	@Test
	void aLibraryGoesOnlyThroughWhatIsNew(@TempDir(cleanup = CleanupMode.NEVER) Path game) throws Exception {
		join(game, "late-stand", Fair.class.getName() + "::start");
		assertEquals(Set.of("fruit[pear]", "fish[cod]"), Set.copyOf(Fair.OPENED));
		assertEquals(2, Fair.OPENED.size());
		assertEquals(Set.of("fruit", "tea", "fish"), Fair.STANDS.keySet());
		assertEquals("[apple, pear]", Arrays.toString(Fair.STANDS.get("fruit")));
		assertEquals(Map.of("apple", List.of("one", "two")), Fair.prices);
		assertEquals(Map.of("apple", "cheap", "fish", "fresh"), Fair.offers);
		assertFalse(Fair.finished, "the library does it again");
		assertTrue(Fair.closed);
	}

	@Test
	void aLibraryStartsWhatItFindsInNewMods(@TempDir(cleanup = CleanupMode.NEVER) Path game) throws Exception {
		join(game, "late-market", Market.class.getName() + "::start");
		assertEquals(List.of(7), Market.SOLD);
	}

	@Test
	void aNewLibraryStartsByItself(@TempDir(cleanup = CleanupMode.NEVER) Path game) throws Exception {
		join(game, "mod-p", "mod.p.ModP", "mod/p/ModP.class", "mod/p/ModP$Names.class");
		assertEquals(List.of("library", "names"), ModP.STEPS);
	}

	private static void join(Path game, String id, String start, String... classes) throws Exception {
		Path jar = game.resolve(id + ".jar");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			out.putNextEntry(new ZipEntry("fabric.mod.json"));
			String about = "{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"1.0.0\", \"entrypoints\": {\"main\": [\"" + start + "\"]}}";
			out.write(about.getBytes(StandardCharsets.UTF_8));
			for (String name : classes) {
				out.putNextEntry(new ZipEntry(name));
				out.write(Files.readAllBytes(Path.of(System.getProperty("mini.live")).resolve(name)));
			}
		}
		LiveLoader loader = new LiveLoader(game);
		assertEquals(List.of(), loader.join(loader.look(List.of(jar))).problems());
	}

	private static List<String> heard(Event<Listener> event) {
		List<String> log = new ArrayList<>();
		event.invoker().hear(log);
		return log;
	}

	private static Event<Listener> event() {
		return EventFactory.of(listeners -> log -> listeners.forEach(listener -> listener.hear(log)));
	}

	private static void set(String mod, boolean on) {
		SwitchResult result = SwitchBoard.set(mod, on);
		assertEquals(List.of(), result.problems());
	}
}
