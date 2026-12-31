package dev.qdhshamiro.livemods.engine.boot;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/**
 * Mods that never get a switch: the game, Java, the loader, the language of other mods, Fabric API and LiveMods. FerriteCore
 * keeps the values of all blocks in tables of its own, which it only fills while a block is made. Without them the game
 * cannot even save the world.
 */
public final class AlwaysOn implements Predicate<String> {
	private static final Set<String> IDS = Set.of("fabricloader", "mixinextras", "fabric-api", "fabric",
			"fabric-language-kotlin", "ferritecore", "livemods", "livemods-engine");

	public static final AlwaysOn MODS = new AlwaysOn();
	/** The one for permissions only sounds like a part of Fabric API. It is a library that many mods bring along. */
	private static final Pattern FABRIC_API_MODULE = Pattern.compile("fabric-(api-base|(?!permissions-api-v0)[a-z-]+-v\\d+)");

	private final Map<String, Boolean> known = new ConcurrentHashMap<>();

	private AlwaysOn() {
	}

	@Override
	public boolean test(String modId) {
		return known.computeIfAbsent(modId, AlwaysOn::check);
	}

	/** A mod that comes into the running game. The loader may not know it yet, and an unknown mod would stay on forever. */
	public void joins(String modId) {
		known.put(modId, isByName(modId));
	}

	/** It did not work out. */
	public void leaves(String modId) {
		known.remove(modId);
	}

	/** Whether the name alone is enough to tell. */
	public static boolean isByName(String modId) {
		return IDS.contains(modId) || FABRIC_API_MODULE.matcher(modId).matches();
	}

	private static boolean check(String modId) {
		if (isByName(modId)) return true;
		Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(modId);
		if (mod.isEmpty() || mod.get().getMetadata().getType().equals("builtin")) return true;
		for (Optional<ModContainer> outer = mod.get().getContainingMod(); outer.isPresent(); outer = outer.get().getContainingMod()) {
			if (outer.get().getMetadata().getId().equals("fabric-api")) return true;
		}
		return false;
	}
}
