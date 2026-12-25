package dev.qdhshamiro.livemods.engine.mixin;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.qdhshamiro.livemods.engine.compat.Gated;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * Balm up to version 21.10 keeps its handlers in a map of its own, and those for ticks of players and entities in lists
 * that several of its classes go through.
 */
@Pseudo
@Mixin(targets = "net.blay09.mods.balm.fabric.event.FabricBalmEvents", remap = false)
abstract class BalmMapMixin {
	@WrapWithCondition(method = "fireEventHandler", require = 0,
			at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
	private boolean livemods$whileOn(Consumer<?> handler, Object event) {
		return ModOwners.isOn(handler);
	}

	@ModifyVariable(method = "onTickEvent", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private Object livemods$gated(Object handler) {
		return Gated.handler(handler);
	}
}
