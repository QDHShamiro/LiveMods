package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.gate.Gates;

/** The world read its recipes, loot and tags before the new mods came. */
public final class MissedData extends LatePart {
	private static final Logger LOG = LogUtils.getLogger();

	@Override
	public String name() {
		return "data";
	}

	/** What other parts tell the new mods in a moment can already need their entries. */
	@Override
	void expect(Minecraft client, BitSet mods) {
		boolean hasThings = LateRegistries.hadNew();
		IntegratedServer world = client.getSingleplayerServer();
		//? if >=1.21.2 {
		WorldRegistries.takeOver();
		if (world != null && client.level != null && (hasThings || hasData(mods) || WorldRegistries.lacksOne(world))) {
			HeldWorld.hold(client, HeldWorld.LONGEST);
			try {
				WorldRegistries.join(client, world);
			} catch (RuntimeException e) {
				LOG.error("The data of new mods does not fit into the open world, it may when the world opens again", e);
			}
		}
		//?}
		//? if >=26.1
		//if (hasThings || hasData(mods)) LateRegistries.giveComponents(client);
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		IntegratedServer world = client.getSingleplayerServer();
		if (world == null || !hasData(mods) && !Listeners.any(CommandRegistrationCallback.EVENT, mods)) return;
		MissedStart.tellLater(world, () -> reload(world));
	}

	/** Everything is there when this is over. */
	static void reload(MinecraftServer world) {
		world.getCommands().performPrefixedCommand(world.createCommandSourceStack().withSuppressedOutput(), "reload");
	}

	static boolean hasData(BitSet mods) {
		return mods.stream().mapToObj(Gates::nameOf).anyMatch(MissedData::hasData);
	}

	private static boolean hasData(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).filter(each -> each.findPath("data").isPresent() || each.findPath("resourcepacks").isPresent()).isPresent();
	}
}
