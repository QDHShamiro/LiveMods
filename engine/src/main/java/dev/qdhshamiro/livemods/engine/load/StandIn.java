package dev.qdhshamiro.livemods.engine.load;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.impl.ModContainerImpl;

/**
 * Only one mod can draw blocks for Fabric API. Fabric API has a simple one for games without such a mod, and with another
 * one from the start it would not have been used. So it makes room as soon as the other one joins.
 */
final class StandIn {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	/** Mods that draw blocks have this in their file. */
	private static final String DRAWS = "fabric-renderer-api-v1:contains_renderer";
	private static final String ID = "fabric-renderer-indigo";
	/** Who draws is written in one of these, depending on the version of Fabric API. */
	private static final List<String> PLACES = List.of(
			"net.fabricmc.fabric.impl.client.renderer.RendererManager",
			"net.fabricmc.fabric.impl.renderer.RendererManager",
			"net.fabricmc.fabric.impl.renderer.RendererAccessImpl");

	private final boolean isNeeded;
	private Set<String> mixins = Set.of();
	private Runnable back = () -> { };

	StandIn(NewMods fresh) {
		isNeeded = fresh.mods().stream().anyMatch(StandIn::draws);
	}

	private static boolean draws(ModContainer mod) {
		return mod.getMetadata().containsCustomValue(DRAWS);
	}

	/** @throws NotLiveException if a mod draws already and stays */
	static void check(Collection<ModContainerImpl> mods, Collection<ModContainerImpl> gone, Collection<ModContainer> loaded) throws NotLiveException {
		if (mods.stream().noneMatch(StandIn::draws)) return;
		Set<String> leaving = new HashSet<>();
		gone.forEach(mod -> leaving.add(mod.getMetadata().getId()));
		for (ModContainer mod : loaded) {
			if (draws(mod) && !leaving.contains(mod.getMetadata().getId())) throw NotLiveException.never(mod.getMetadata().getName() + " draws the blocks already, only one mod can do that", null);
		}
	}

	/** Its mixins have to leave the classes together with the next join, see {@link #mixins()}. */
	void leave() throws NotLiveException {
		ModContainer mod = isNeeded ? FabricLoader.getInstance().getModContainer(ID).orElse(null) : null;
		if (mod == null) return;
		mixins = Set.copyOf(((ModContainerImpl) mod).getMetadata().getMixinConfigs(FabricLoader.getInstance().getEnvironmentType()));
		back = LateMods.retire(mixins, ID);
	}

	Set<String> mixins() {
		return mixins;
	}

	void undo() {
		back.run();
	}

	/** While mods start, the first one that wants to draw gets the place. */
	void free() {
		if (!isNeeded) return;
		for (String name : PLACES) {
			try {
				free(Class.forName(name, true, StandIn.class.getClassLoader()));
			} catch (ClassNotFoundException otherVersion) {
				continue;
			} catch (ReflectiveOperationException e) {
				LOG.warn("The new mod cannot draw blocks, {} looks different in this version of Fabric API", name, e);
			}
		}
	}

	private static void free(Class<?> type) throws ReflectiveOperationException {
		Field place = type.getDeclaredField("activeRenderer");
		place.setAccessible(true);
		Object holder = Modifier.isStatic(place.getModifiers()) ? null : type.getField("INSTANCE").get(null);
		Object old = place.get(holder);
		place.set(holder, null);
		Start.after(() -> {
			try {
				if (place.get(holder) == null) place.set(holder, old);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		});
	}
}
