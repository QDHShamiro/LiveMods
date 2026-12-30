package dev.qdhshamiro.livemods.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.client.Options;

/** Fabric's test puts back the options that it saw at the start, and knows nothing of a key that a mod adds later. */
@Mixin(Options.class)
abstract class OptionsMixin {
	@Redirect(method = "processOptions", at = @At(value = "INVOKE", target = "Ljava/lang/String;equals(Ljava/lang/Object;)Z"))
	private boolean livemods$keepNewKeys(String current, Object restored) {
		return restored == null || current.equals(restored);
	}
}
