package dev.qdhshamiro.livemods.engine.load;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.boost.MissedMain;
import dev.qdhshamiro.livemods.engine.boost.LateObjects;
import dev.qdhshamiro.livemods.engine.boost.MissedBoot;
import dev.qdhshamiro.livemods.engine.event.EventSwitch;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.impl.ModContainerImpl;

/** The first moments of mods that have just joined. A mod that fails stays off, and so does everything that needs it. */
final class Start {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static volatile boolean running;
	private static final List<Runnable> AFTER = new ArrayList<>();

	private final List<ModContainerImpl> mods;
	private final Set<String> ids;
	private final List<Path> jars;
	private final Set<String> failed = new LinkedHashSet<>();
	private final Set<String> woken = new LinkedHashSet<>();
	private final List<String> problems = new ArrayList<>();

	/** @param jars where their classes come from */
	Start(NewMods fresh, List<Path> jars) {
		this.jars = jars;
		mods = fresh.mods();
		ids = fresh.ids();
	}

	static boolean isRunning() {
		return running;
	}

	static void after(Runnable step) {
		AFTER.add(step);
	}

	/** From now on the game takes what new mods bring. What they add to the start of its classes runs before they start themselves. */
	void open() {
		running = true;
		problems.addAll(SwitchBoard.starting(ids));
	}

	/** @param nanos when it all began */
	Joined run(long nanos) {
		SwitchBoard.forgetGraph();
		for (ModContainerImpl mod : mods) attempt(mod.getMetadata().getId(), () -> LoaderAccess.addAdapters(mod));
		for (ModContainerImpl mod : mods) attempt(mod.getMetadata().getId(), () -> LoaderAccess.addEntrypoints(mod));
		for (String id : ids) wakeWhatItNeeds(id);
		try {
			start("preLaunch", "onPreLaunch", PreLaunchEntrypoint.class, PreLaunchEntrypoint::onPreLaunch);
			MissedMain.run();
			MissedBoot.run(ids);
			startYumi(YumiStart.MAIN);
			start("main", "onInitialize", ModInitializer.class, ModInitializer::onInitialize);
			if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) start("client", "onInitializeClient", ClientModInitializer.class, ClientModInitializer::onInitializeClient);
			if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) startYumi(YumiStart.CLIENT);
		} finally {
			close();
		}

		Set<String> on = new LinkedHashSet<>();
		Set<String> broken = new LinkedHashSet<>();
		for (String id : ids) (isBroken(id) ? broken : on).add(id);
		for (String id : broken) {
			Gates.fail(id);
			leaveEvents(id);
		}
		LateObjects.runLast(on);
		if (!on.isEmpty()) problems.addAll(SwitchBoard.joined(on));
		for (String id : on) problems.addAll(SwitchBoard.set(id, true).problems());
		if (on.isEmpty()) {
			for (String id : woken) problems.addAll(SwitchBoard.set(id, false).problems());
			woken.clear();
		}
		return new Joined(on, broken, woken, System.nanoTime() - nanos, List.copyOf(problems));
	}

	void close() {
		if (!running) return;
		String mine = String.join(", ", ids);
		for (Throwable problem : end()) problems.add(mine + ": " + problem);
	}

	/** Lets the game take what new mods bring in this step as well. */
	static void during(Runnable step) {
		if (running) {
			step.run();
			return;
		}
		List<Throwable> failures;
		running = true;
		try {
			step.run();
		} finally {
			failures = end();
		}
		if (!failures.isEmpty()) throw new IllegalStateException(failures.get(0));
	}

	/** What was opened first is the last to close. */
	private static List<Throwable> end() {
		List<Throwable> failures = new ArrayList<>();
		for (int i = AFTER.size() - 1; i >= 0; i--) {
			try {
				AFTER.get(i).run();
			} catch (RuntimeException | LinkageError e) {
				LOG.error("The start of a new mod did not end well", e);
				failures.add(e);
			}
		}
		AFTER.clear();
		running = false;
		return failures;
	}

	/** It has heard its own events at its start and must not hear them any more. */
	private void leaveEvents(String id) {
		BitSet gate = new BitSet();
		gate.set(Gates.gateOf(id));
		try {
			EventSwitch.refresh(gate);
		} catch (ReflectiveOperationException e) {
			problems.add(id + ": " + e);
		}
	}

	private void wakeWhatItNeeds(String id) {
		for (String needed : SwitchBoard.preview(id, true)) {
			if (ids.contains(needed)) continue;
			SwitchResult result = SwitchBoard.set(needed, true);
			woken.addAll(result.moved());
			problems.addAll(result.problems());
		}
	}

	/** @param method what {@code initialize} calls */
	private <T> void start(String key, String method, Class<T> type, Consumer<T> initialize) {
		for (ModContainerImpl mod : mods) attempt(mod.getMetadata().getId(), () -> withHooks(() -> letLibrariesStart(mod, key, method)));
		for (EntrypointContainer<T> entry : FabricLoader.getInstance().getEntrypointContainers(key, type)) {
			String id = entry.getProvider().getMetadata().getId();
			// an older copy of a library has the same id and has started long ago
			if (!mods.contains(entry.getProvider()) || isBroken(id)) continue;
			attempt(id, () -> {
				withHooks(() -> initialize.accept(entry.getEntrypoint()));
				LateMods.joinStrays(id, LoaderAccess.mixinVersion((ModContainerImpl) entry.getProvider()), jars);
			});
		}
		problems.addAll(SwitchBoard.started(ids, key));
	}

	private void startYumi(String key) {
		boolean hasStarted = false;
		for (ModContainerImpl mod : mods) {
			if (!YumiStart.uses(mod, key) || isBroken(mod.getMetadata().getId())) continue;
			boolean isFirst = !hasStarted;
			hasStarted = true;
			attempt(mod.getMetadata().getId(), () -> {
				if (!YumiStart.isNew(ids)) withHooks(() -> YumiStart.start(mod, key));
				else if (isFirst && key.equals(YumiStart.MAIN)) withHooks(YumiStart::startLibrary);
			});
		}
	}

	/** In a normal start the hooks of all mods are there before the first one runs. */
	private void withHooks(Step step) throws Throwable {
		Gates.starting(ids.stream().filter(id -> !isBroken(id)).toList());
		try {
			step.run();
		} finally {
			Gates.started();
		}
	}

	/** Those that run already. A new one looks for the mods that use it by itself. */
	private void letLibrariesStart(ModContainerImpl mod, String key, String method) throws Throwable {
		Set<String> libraries = new LinkedHashSet<>();
		for (ModDependency each : mod.getMetadata().getDependencies()) {
			if (each.getKind().isPositive()) FabricLoader.getInstance().getModContainer(each.getModId()).ifPresent(library -> libraries.add(library.getMetadata().getId()));
		}
		libraries.removeAll(ids);
		for (String library : libraries) {
			for (LibraryCall call : LibraryCall.of((ModContainerImpl) FabricLoader.getInstance().getModContainer(library).orElseThrow(), key, method)) {
				for (EntrypointContainer<?> entry : FabricLoader.getInstance().getEntrypointContainers(call.key(), call.type())) {
					if (entry.getProvider() == mod) call.start(entry);
				}
			}
		}
	}

	/** Whether the mod or one that has to go on with it has failed. */
	private boolean isBroken(String id) {
		return failed.contains(id) || !Collections.disjoint(SwitchBoard.preview(id, true), failed);
	}

	private interface Step {
		void run() throws Throwable;
	}

	/** The game goes on, no matter what a mod throws. */
	private void attempt(String id, Step step) {
		try {
			step.run();
		} catch (Throwable e) {
			LOG.error("{} failed at its start", id, e);
			failed.add(id);
			problems.add(id + ": " + e);
		}
	}
}
