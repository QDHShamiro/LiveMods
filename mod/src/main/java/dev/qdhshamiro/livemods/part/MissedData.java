package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

import net.fabricmc.loader.api.FabricLoader;

import dev.qdhshamiro.livemods.engine.gate.Gates;

/** The world read its recipes, loot and tags before the new mods came. */
public final class MissedData extends LatePart {
	@Override
	public String name() {
		return "data";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		IntegratedServer world = client.getSingleplayerServer();
		if (world == null || mods.stream().mapToObj(Gates::nameOf).noneMatch(MissedData::hasData)) return;
		MissedStart.tellLater(world, () -> world.getCommands().performPrefixedCommand(world.createCommandSourceStack().withSuppressedOutput(), "reload"));
	}

	private static boolean hasData(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).flatMap(each -> each.findPath("data")).isPresent();
	}
}
