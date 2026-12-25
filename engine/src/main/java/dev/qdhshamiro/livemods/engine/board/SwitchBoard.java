package dev.qdhshamiro.livemods.engine.board;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.event.EventSwitch;
import dev.qdhshamiro.livemods.engine.gate.Gates;

/** Turns mods off and on. Belongs to the main thread of the game, between two ticks. */
public final class SwitchBoard {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final List<Part> PARTS = new CopyOnWriteArrayList<>();
	private static ModGraph graph;

	/** Something besides mixins and events that has to follow, for example keys or packets. */
	public interface Part {
		String name();

		/** The mods are about to go off and still react, the last chance for them to clean up. */
		default void beforeOff(Set<String> mods) {
		}

		/** All switches have moved. */
		void after(Set<String> mods, boolean on);
	}

	private interface Step {
		void run() throws ReflectiveOperationException;
	}

	private SwitchBoard() {
	}

	public static void add(Part part) {
		PARTS.add(part);
	}

	/** The mods that would move with this one, itself included. Empty if it has no switch or stands there already. */
	public static synchronized Set<String> preview(String modId, boolean on) {
		ModGraph mods = graph();
		if (mods.get(modId) == null || Gates.isOn(modId) == on) return Set.of();
		return on ? mods.onWith(modId, Gates::isOn) : mods.offWith(modId, Gates::isOn);
	}

	public static synchronized SwitchResult set(String modId, boolean on) {
		Set<String> mods = preview(modId, on);
		List<String> problems = new ArrayList<>();
		long start = System.nanoTime();
		if (!mods.isEmpty()) {
			if (!on) PARTS.forEach(part -> attempt(part.name(), problems, () -> part.beforeOff(mods)));
			BitSet gates = new BitSet();
			for (String mod : mods) {
				gates.set(Gates.gateOf(mod));
				Gates.set(mod, on);
			}
			attempt("events", problems, () -> EventSwitch.refresh(gates));
			PARTS.forEach(part -> attempt(part.name(), problems, () -> part.after(mods, on)));
		}
		return new SwitchResult(mods, on, System.nanoTime() - start, List.copyOf(problems));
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
		try {
			step.run();
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			LOG.error("Switching {} failed", name, e);
			problems.add(name + ": " + e);
		}
	}
}
