package dev.qdhshamiro.livemods.mixin;

//? if <1.21.11
//import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.restart.KeepGoing;

/** The world of a single player goes on like the rest of the game. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	//? if >=1.21.11 {
	@WrapOperation(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;processPacketsAndTick(Z)V"))
	private void livemods$keepGoing(MinecraftServer server, boolean hurry, Operation<Void> tick) {
		KeepGoing.tick(() -> tick.call(server, hurry));
	}
	//?} else {
	/*@WrapOperation(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;tickServer(Ljava/util/function/BooleanSupplier;)V"))
	private void livemods$keepGoing(MinecraftServer server, BooleanSupplier hasTime, Operation<Void> tick) {
		KeepGoing.tick(() -> tick.call(server, hasTime));
	}
	*///?}
}
