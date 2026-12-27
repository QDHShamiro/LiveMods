package mod.c.mixin.castle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Castle;
import mini.game.Tower;

@Mixin(Tower.class)
abstract class TowerMixin {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void built(CallbackInfo info) {
		Castle.LOG.add("c builds");
	}
}
