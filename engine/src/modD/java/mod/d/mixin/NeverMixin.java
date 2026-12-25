package mod.d.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Porch;

/** Does not fit, but {@link mod.d.Plugin} leaves it out. */
@Mixin(Porch.class)
abstract class NeverMixin {
	@Inject(method = "notThere", at = @At("HEAD"))
	private void never(CallbackInfo info) {
	}
}
