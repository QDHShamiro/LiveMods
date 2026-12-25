package dev.qdhshamiro.livemods.engine.mixin;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * GlitchCore reads the kind of an event from the class of its listener, so the listener stays as it is and is asked for
 * its switch when it is called.
 */
@Pseudo
@Mixin(targets = "glitchcore.event.EventManager", remap = false)
abstract class GlitchCoreEventMixin {
	@WrapWithCondition(method = "fire", require = 0,
			at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
	private static boolean livemods$whileOn(Consumer<?> listener, Object event) {
		return ModOwners.isOn(listener);
	}
}
