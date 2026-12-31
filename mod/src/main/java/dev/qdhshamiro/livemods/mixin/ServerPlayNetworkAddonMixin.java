package dev.qdhshamiro.livemods.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.fabricmc.fabric.impl.networking.server.ServerPlayNetworkAddon;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import dev.qdhshamiro.livemods.part.MissedStart;

/** The player tells the world what new mods can receive, and those hear of that before they know the world. */
@Mixin(value = ServerPlayNetworkAddon.class, remap = false)
abstract class ServerPlayNetworkAddonMixin {
	@Shadow
	@Final
	private MinecraftServer server;

	@WrapMethod(method = "invokeRegisterEvent")
	private void livemods$wait(List<Identifier> channels, Operation<Void> original) {
		if (!MissedStart.tellAfterNews(server, () -> original.call(channels))) original.call(channels);
	}
}
