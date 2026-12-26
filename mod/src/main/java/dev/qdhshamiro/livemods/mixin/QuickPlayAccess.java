package dev.qdhshamiro.livemods.mixin;

//? if >=1.20 {
import net.minecraft.client.Minecraft;
import net.minecraft.client.quickplay.QuickPlay;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The way back to where the player was, which the game itself only takes right at its start. */
@Mixin(QuickPlay.class)
public interface QuickPlayAccess {
	@Invoker("joinSingleplayerWorld")
	static void livemods$joinWorld(Minecraft client, String folder) {
		throw new AssertionError();
	}

	@Invoker("joinMultiplayerWorld")
	static void livemods$joinServer(Minecraft client, String address) {
		throw new AssertionError();
	}
}
//?}
