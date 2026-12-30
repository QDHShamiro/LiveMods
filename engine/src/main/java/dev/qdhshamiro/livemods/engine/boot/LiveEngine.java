package dev.qdhshamiro.livemods.engine.boot;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.gate.GateExtension;
import dev.qdhshamiro.livemods.engine.gate.GatedRedirectInfo;
import dev.qdhshamiro.livemods.engine.gate.HookPlaces;

/** Connects the switches to Mixin. If a loader version does not fit, the game still starts, only without live switching. */
public final class LiveEngine {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static volatile String problem = "not installed";

	private LiveEngine() {
	}

	/** @return null if live switching works, otherwise the reason why not */
	public static String problem() {
		return problem;
	}

	static synchronized void install() {
		if (problem == null) return;
		try {
			// first, so that a wrapped method takes the switch of an overwrite along
			addExtension(new GateExtension(AlwaysOn.MODS), true);
			addExtension(new HookPlaces(LiveEngine::toTheEnd), false);
			InjectionInfo.register(GatedRedirectInfo.class);
			problem = null;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			problem = e.toString();
			LOG.error("Live switching is off, this Fabric Loader version is not supported", e);
			return;
		}
		try {
			OpenGame.watch();
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			LOG.warn("Some mods will need a restart, because this Fabric Loader version does not let LiveMods open the game", e);
		}
	}

	/** The registry is closed at this point, so the list has to be swapped the way MixinExtras does it. */
	private static void addExtension(IExtension extension, boolean isFirst) throws ReflectiveOperationException {
		Extensions registry = extensions();
		@SuppressWarnings("unchecked")
		List<IExtension> all = (List<IExtension>) field("extensions").get(registry);
		all.add(isFirst ? 0 : all.size(), extension);
		setActive(registry, extension, isFirst);
	}

	private static void toTheEnd(IExtension extension) {
		Extensions registry = extensions();
		List<IExtension> active = registry.getActiveExtensions();
		if (active.get(active.size() - 1) == extension) return;
		try {
			setActive(registry, extension, false);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void setActive(Extensions registry, IExtension extension, boolean isFirst) throws ReflectiveOperationException {
		List<IExtension> active = new ArrayList<>(registry.getActiveExtensions());
		active.remove(extension);
		active.add(isFirst ? 0 : active.size(), extension);
		field("activeExtensions").set(registry, List.copyOf(active));
	}

	private static Extensions extensions() {
		return (Extensions) ((IMixinTransformer) MixinEnvironment.getDefaultEnvironment().getActiveTransformer()).getExtensions();
	}

	private static Field field(String name) throws ReflectiveOperationException {
		Field field = Extensions.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
