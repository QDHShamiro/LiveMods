package mod.c.mixin.tea;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Teapot;

@Mixin(Teapot.class)
abstract class TeapotMixin {
	@Unique
	private String label;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void labelled(String tea, CallbackInfo info) {
		label = tea.toUpperCase();
	}

	@ModifyReturnValue(method = "describe", at = @At("RETURN"))
	private String withLabel(String text) {
		return text + ", " + label;
	}
}
