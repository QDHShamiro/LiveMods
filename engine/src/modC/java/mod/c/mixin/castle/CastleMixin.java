package mod.c.mixin.castle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Castle;

@Mixin(Castle.class)
abstract class CastleMixin {
	@Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lmini/game/Tower;<init>()V"))
	private void beforeTheTower(CallbackInfo info) {
		Castle.LOG.add("c plans");
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void afterTheTower(CallbackInfo info) {
		Castle.LOG.add("c is done");
	}
}
