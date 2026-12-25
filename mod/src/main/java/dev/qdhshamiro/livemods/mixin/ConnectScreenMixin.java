package dev.qdhshamiro.livemods.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
//? if >=1.20.5
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.menu.ServerWatch;

@Mixin(ConnectScreen.class)
abstract class ConnectScreenMixin {
	//? if >=1.20.5 {
	@Inject(method = "startConnecting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ConnectScreen;connect(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/multiplayer/resolver/ServerAddress;Lnet/minecraft/client/multiplayer/ServerData;Lnet/minecraft/client/multiplayer/TransferState;)V"))
	private static void livemods$joins(Screen parent, Minecraft client, ServerAddress address, ServerData server, boolean isQuickPlay, TransferState transfer, CallbackInfo info) {
	//?} else if >=1.20 {
	/*@Inject(method = "startConnecting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ConnectScreen;connect(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/multiplayer/resolver/ServerAddress;Lnet/minecraft/client/multiplayer/ServerData;)V"))
	private static void livemods$joins(Screen parent, Minecraft client, ServerAddress address, ServerData server, boolean isQuickPlay, CallbackInfo info) {
	*///?} else if >=1.19.3 {
	/*@Inject(method = "startConnecting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ConnectScreen;connect(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/multiplayer/resolver/ServerAddress;Lnet/minecraft/client/multiplayer/ServerData;)V"))
	private static void livemods$joins(Screen parent, Minecraft client, ServerAddress address, ServerData server, CallbackInfo info) {
	*///?} else {
	/*@Inject(method = "startConnecting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ConnectScreen;connect(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/multiplayer/resolver/ServerAddress;)V"))
	private static void livemods$joins(Screen parent, Minecraft client, ServerAddress address, ServerData server, CallbackInfo info) {
	*///?}
		ServerWatch.joins(server.ip);
	}
}
