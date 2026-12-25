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
			addExtension(new GateExtension(AlwaysOn.MODS));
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
	private static void addExtension(IExtension extension) throws ReflectiveOperationException {
		IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getDefaultEnvironment().getActiveTransformer();
		Extensions registry = (Extensions) transformer.getExtensions();
		for (String name : new String[] {"extensions", "activeExtensions"}) {
			Field field = Extensions.class.getDeclaredField(name);
			field.setAccessible(true);
			@SuppressWarnings("unchecked")
			List<IExtension> current = (List<IExtension>) field.get(registry);
			if (name.equals("extensions")) {
				current.add(0, extension);
			} else {
				// first, so that a wrapped method takes the switch of an overwrite along
				List<IExtension> active = new ArrayList<>(current);
				active.add(0, extension);
				field.set(registry, List.copyOf(active));
			}
		}
	}
}
