package mod.p.mixin;

import mini.game.Cellar;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Cellar.class)
abstract class CellarMixin {
	@Inject(method = "describe", at = @At("RETURN"), cancellable = true)
	private void paint(CallbackInfoReturnable<String> info) {
		info.setReturnValue("painted " + info.getReturnValue());
	}
}
