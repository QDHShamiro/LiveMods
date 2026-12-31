package dev.qdhshamiro.livemods.engine.load;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.impl.ModContainerImpl;

/** Old copies of mods that step back for new ones: switched off for good, unknown to the loader and to Mixin. */
final class Replacement {
	private final List<ModContainerImpl> old;
	/** Takes back what has happened so far, the last step first. */
	private final List<Runnable> back = new ArrayList<>();
	private final Set<String> wereOff = new LinkedHashSet<>();
	/** Mods that need the old copy and went off with it. */
	private final Set<String> waiting = new LinkedHashSet<>();
	private final Set<Integer> gates = new LinkedHashSet<>();

	Replacement(List<ModContainerImpl> old) {
		this.old = old;
	}

	private static String id(ModContainerImpl mod) {
		return mod.getMetadata().getId();
	}

	/** Nothing of the old copies runs from here on. {@link #undo()} takes it back. */
	void start() throws NotLiveException {
		if (old.isEmpty()) return;
		Set<String> ids = new LinkedHashSet<>();
		old.forEach(mod -> ids.add(id(mod)));
		for (String id : ids) {
			if (!Gates.isOn(id)) wereOff.add(id);
			waiting.addAll(SwitchBoard.set(id, false).moved());
		}
		waiting.removeAll(ids);
		back.add(() -> {
			for (String id : ids) if (!wereOff.contains(id)) SwitchBoard.set(id, true);
			waiting.forEach(id -> SwitchBoard.set(id, true));
		});
		for (ModContainerImpl mod : old) retire(mod);
	}

	private void retire(ModContainerImpl mod) throws NotLiveException {
		String id = id(mod);
		gates.add(Gates.gateOf(id));
		String gone = Gates.retire(id);
		HookRegistry.rename(id, gone);
		back.add(() -> {
			Gates.revive(gone);
			HookRegistry.rename(gone, id);
		});
		Set<String> configs = Set.copyOf(mod.getMetadata().getMixinConfigs(FabricLoader.getInstance().getEnvironmentType()));
		if (!configs.isEmpty()) back.add(LateMods.retire(configs, gone));
	}

	void undo() {
		for (int i = back.size() - 1; i >= 0; i--) back.get(i).run();
		back.clear();
		SwitchBoard.forgetGraph();
	}

	/** The new copies are in. What the old ones have registered by name is in the way of their start. */
	List<String> clear() {
		System.out.println("DBG clear " + old + " " + gates);
		return old.isEmpty() ? List.of() : SwitchBoard.retired(gates);
	}

	/** After the start of the new copies. */
	List<String> finish(Collection<String> broken) {
		List<String> problems = new ArrayList<>();
		for (String id : waiting) {
			if (FabricLoader.getInstance().isModLoaded(id)) problems.addAll(SwitchBoard.set(id, true).problems());
		}
		for (String id : wereOff) {
			if (!broken.contains(id)) problems.addAll(SwitchBoard.set(id, false).problems());
		}
		return problems;
	}
}
