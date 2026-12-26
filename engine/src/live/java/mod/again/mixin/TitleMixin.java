package mod.again.mixin;

import mini.game.Porch;
import mod.again.Again;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Porch.class)
abstract class TitleMixin {
	@Unique
	private String signed;

	@Inject(method = "title", at = @At("RETURN"), cancellable = true)
	private void sign(CallbackInfoReturnable<String> info) {
		signed = Again.version;
		info.setReturnValue(info.getReturnValue() + " of " + signed);
	}
}
