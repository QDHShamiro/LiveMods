package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Game;

@Mixin(Game.class)
abstract class OnceMixin {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void created(CallbackInfo info) {
	}
}
