package dev.qdhshamiro.livemods.engine.board;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.event.EventSwitch;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/** Turns mods off and on. Belongs to the main thread of the game, between two ticks. */
public final class SwitchBoard {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	/** From this many nanoseconds on the player notices a step of switching, the log says which one it was. */
	private static final long NOTICED = 50_000_000;
	private static final List<Part> PARTS = new CopyOnWriteArrayList<>();
	private static ModGraph graph;

	/** Something besides mixins and events that has to follow, for example keys or packets. */
	public interface Part {
		String name();

		/** New mods are about to come into the running game, nothing has changed yet. */
		default void joining() throws ReflectiveOperationException {
		}

		/** New mods came into the running game and have their first moment next. */
		default void starting(BitSet gates) throws ReflectiveOperationException {
		}

		/**
		 * New mods in the running game have done what they do at one of the moments of a start.
		 *
		 * @param key the name of the entrypoints that have just run, like {@code main}
		 */
		default void started(BitSet gates, String key) throws ReflectiveOperationException {
		}

		/** New mods have just had their first moment in the running game. They are still off and go on next. */
		default void joined(BitSet gates) throws ReflectiveOperationException {
		}

		/** The mods are about to go off and still react, the last chance for them to clean up. */
		default void beforeOff(BitSet gates) throws ReflectiveOperationException {
		}

		/**
		 * These mods, which are off, will never go on again, new copies take their place. What they have registered under a
		 * name has to go now, or the new copies cannot take the same names.
		 */
		default void retired(BitSet gates) throws ReflectiveOperationException {
		}

		/** @return why this mod cannot make room for a new copy of itself, null if it can */
		default String keeps(String modId) {
			return null;
		}

		/** All switches have moved. */
		default void after(BitSet gates, boolean on) throws ReflectiveOperationException {
		}
	}

	private interface Step {
		void run() throws ReflectiveOperationException;
	}

	private interface News {
		void tell(Part part, BitSet gates) throws ReflectiveOperationException;
	}

	private SwitchBoard() {
	}

	public static void add(Part part) {
		PARTS.add(part);
	}

	/** The mods that would move with this one, itself included. Empty if it has no switch or stands there already. */
	public static synchronized Set<String> preview(String modId, boolean on) {
		return preview(modId, on, Gates::isOn);
	}

	/** @param isOn how the mods stand before that */
	public static synchronized Set<String> preview(String modId, boolean on, Predicate<String> isOn) {
		ModGraph mods = graph();
		if (mods.get(modId) == null || isOn.test(modId) == on) return Set.of();
		return on ? mods.onWith(modId, isOn) : mods.offWith(modId, isOn);
	}

	/** The mods that the next start cannot load without the jar of this one, itself included. Empty if it does not run. */
	public static synchronized Set<String> goneWith(String modId) {
		ModGraph mods = graph();
		return mods.get(modId) == null ? Set.of() : mods.goneWith(modId);
	}

	/** Whether the player can turn this mod off and on. */
	public static synchronized boolean hasSwitch(String modId) {
		ModNode mod = graph().get(modId);
		return mod != null && !mod.alwaysOn();
	}

	/** Moves nothing if one of these mods can only change with a restart. */
	public static synchronized SwitchResult set(String modId, boolean on) {
		return move(preview(modId, on), on);
	}

	/** Turns a mod on, and with it the others. One of them that needs something else that is off stays off. */
	public static synchronized SwitchResult back(String modId, Set<String> others) {
		Set<String> mods = new LinkedHashSet<>(preview(modId, true));
		for (String other : mods.isEmpty() ? Set.<String>of() : others) {
			Set<String> needs = preview(other, true);
			if (needs.stream().allMatch(need -> mods.contains(need) || others.contains(need))) mods.addAll(needs);
		}
		return move(Collections.unmodifiableSet(mods), true);
	}

	private static SwitchResult move(Set<String> mods, boolean on) {
		if (mods.stream().anyMatch(HookRegistry::isStuck)) return new SwitchResult(Set.of(), on, 0, List.of());
		List<String> problems = new ArrayList<>();
		long start = System.nanoTime();
		if (!mods.isEmpty()) {
			attempt("the safety net", problems, () -> SafetyNet.changed(mods));
			BitSet gates = gatesOf(mods);
			if (!on) PARTS.forEach(part -> attempt(part.name(), problems, () -> part.beforeOff(gates)));
			mods.forEach(mod -> Gates.set(mod, on));
			attempt("events", problems, () -> EventSwitch.refresh(gates));
			PARTS.forEach(part -> attempt(part.name(), problems, () -> part.after(gates, on)));
		}
		return new SwitchResult(mods, on, System.nanoTime() - start, List.copyOf(problems));
	}

	/** New mods are about to come into the running game. They also do if a part has a problem with that. */
	public static void joining() {
		PARTS.forEach(part -> attempt(part.name(), new ArrayList<>(), part::joining));
	}

	/**
	 * New mods came into the running game and start next.
	 *
	 * @return what went wrong, empty if everything worked
	 */
	public static List<String> starting(Set<String> mods) {
		return tell(mods, Part::starting);
	}

	/**
	 * All entrypoints of new mods with this key have run.
	 *
	 * @return what went wrong, empty if everything worked
	 */
	public static List<String> started(Set<String> mods, String key) {
		return tell(mods, (part, gates) -> part.started(gates, key));
	}

	/**
	 * New mods came into the running game and are about to go on.
	 *
	 * @return what went wrong, empty if everything worked
	 */
	public static List<String> joined(Set<String> mods) {
		return tell(mods, Part::joined);
	}

	private static synchronized List<String> tell(Set<String> mods, News news) {
		List<String> problems = new ArrayList<>();
		BitSet gates = gatesOf(mods);
		PARTS.forEach(part -> attempt(part.name(), problems, () -> news.tell(part, gates)));
		return problems;
	}

	/** @return why one of these mods cannot be replaced while the game runs, or null */
	public static String whyKept(Collection<String> mods) {
		for (String mod : mods) {
			for (Part part : PARTS) {
				String reason = part.keeps(mod);
				if (reason != null) return reason;
			}
		}
		return null;
	}

	/**
	 * Old copies of mods make room for new ones.
	 *
	 * @param old their switches
	 * @return what went wrong, empty if everything worked
	 */
	public static synchronized List<String> retired(Collection<Integer> old) {
		BitSet gates = new BitSet();
		old.forEach(gates::set);
		List<String> problems = new ArrayList<>();
		PARTS.forEach(part -> attempt(part.name(), problems, () -> part.retired(gates)));
		forgetGraph();
		return problems;
	}

	private static BitSet gatesOf(Set<String> mods) {
		BitSet gates = new BitSet();
		mods.forEach(mod -> gates.set(Gates.gateOf(mod)));
		return gates;
	}

	/** The game ends. Mods save their settings then, so nobody stays off. */
	public static synchronized void openAll() {
		BitSet gates = Gates.openAll();
		if (!gates.isEmpty()) attempt("events", new ArrayList<>(), () -> EventSwitch.refresh(gates));
	}

	/** The mods changed while the game runs. */
	public static synchronized void forgetGraph() {
		graph = null;
	}

	private static ModGraph graph() {
		if (graph == null) graph = LoadedMods.graph();
		return graph;
	}

	/** One broken mod must not keep the others from switching. */
	private static void attempt(String name, List<String> problems, Step step) {
		long start = System.nanoTime();
		try {
			step.run();
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			LOG.error("Switching {} failed", name, e);
			problems.add(name + ": " + e);
		}
		long took = System.nanoTime() - start;
		if (took >= NOTICED) LOG.info("Switching {} took {} ms", name, took / 1_000_000);
	}
}
