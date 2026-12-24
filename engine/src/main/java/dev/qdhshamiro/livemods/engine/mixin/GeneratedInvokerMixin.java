package dev.qdhshamiro.livemods.engine.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.engine.event.EventSwitch;

/**
 * Since Minecraft 26.4 a background thread generates a faster invoker for all listeners and swaps it in later. It checks
 * twice that the list is still the same. A list that never is the same keeps it out while one of the mods is off.
 */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.base.event.ArrayBackedEvent", remap = false)
abstract class GeneratedInvokerMixin {
	@ModifyExpressionValue(method = "name=/^lambda\\$scheduleUpgrade\\$/", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Lnet/fabricmc/fabric/impl/base/event/ArrayBackedEvent;handlers:[Ljava/lang/Object;"))
	private Object[] livemods$onlyIfAllOn(Object[] all) {
		return EventSwitch.allOn(all) ? all : new Object[0];
	}
}
