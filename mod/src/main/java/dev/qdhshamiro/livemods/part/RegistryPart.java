package dev.qdhshamiro.livemods.part;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.core.Registry;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;

/** What a mod has put into the lists of the game cannot come out again, so a new copy could not put it in. */
public final class RegistryPart implements SwitchBoard.Part {
	@Override
	public String name() {
		return "registries";
	}

	@Override
	public String keeps(String modId) {
		for (Registry<?> registry : LateRegistries.all()) {
			if (registry.keySet().stream().noneMatch(id -> id.getNamespace().equals(modId))) continue;
			String name = FabricLoader.getInstance().getModContainer(modId).map(mod -> mod.getMetadata().getName()).orElse(modId);
			return name + " adds things of its own to the game, changing it needs a restart";
		}
		return null;
	}
}
