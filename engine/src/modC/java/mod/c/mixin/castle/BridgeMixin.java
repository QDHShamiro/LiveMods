package mod.c.mixin.castle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Bridge;
import mini.game.Castle;

/** What the method got is gone, so only one of the hooks can still run. */
@Mixin(Bridge.class)
abstract class BridgeMixin {
	@Inject(method = "lower", at = @At("RETURN"))
	private static void lowered(CallbackInfo info) {
		Castle.LOG.add("c lowers");
	}

	@Inject(method = "lower", at = @At("RETURN"))
	private static void loweredWith(int chains, CallbackInfo info) {
		Castle.LOG.add("c lowers with " + chains);
	}
}
