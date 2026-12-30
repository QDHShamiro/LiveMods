package mod.self.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Gong;

@Mixin(Gong.class)
public abstract class GongMixin {
	@Inject(method = "hit", at = @At("RETURN"), cancellable = true)
	private void twice(CallbackInfoReturnable<String> info) {
		info.setReturnValue(info.getReturnValue() + ' ' + info.getReturnValue());
	}
}
