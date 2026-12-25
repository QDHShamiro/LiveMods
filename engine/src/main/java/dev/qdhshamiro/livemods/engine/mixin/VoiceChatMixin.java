package dev.qdhshamiro.livemods.engine.mixin;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/** Simple Voice Chat calls its plugins from lists in a map. Their events and their audio listeners go through here. */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.plugins.PluginManager", remap = false)
abstract class VoiceChatMixin {
	@WrapWithCondition(method = {"dispatchEvent", "onListenerAudio"}, require = 0,
			at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
	private boolean livemods$whileOn(Consumer<?> listener, Object event) {
		return ModOwners.isOn(listener);
	}
}
