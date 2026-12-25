package mod.g.mixin;

import mini.game.Attic;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Attic.class)
abstract class AtticMixin {
	@Inject(method = "describe", at = @At("RETURN"), cancellable = true)
	private void lamp(CallbackInfoReturnable<String> info) {
		info.setReturnValue(info.getReturnValue() + " and a lamp");
	}
}
