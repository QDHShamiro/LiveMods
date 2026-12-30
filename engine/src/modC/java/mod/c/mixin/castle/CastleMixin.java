package mod.c.mixin.castle;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Castle;
import mini.game.Tower;

@Mixin(Castle.class)
abstract class CastleMixin {
	private static final String RAISE = "Lmini/game/Castle;raise(Ljava/lang/String;I)V";

	@Shadow
	@Final
	public Tower tower;

	@Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lmini/game/Tower;<init>()V"))
	private void beforeTheTower(CallbackInfo info) {
		Castle.LOG.add("c plans");
	}

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = RAISE))
	private void salute(Castle castle, String flag, int height, Operation<Void> raise) {
		raise.call(castle, flag, height);
		Castle.LOG.add(castle.tower == tower ? "c salutes" : "c is lost");
	}

	/** Too late for that. */
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = RAISE))
	private void higher(Castle castle, String flag, int height, Operation<Void> raise) {
		Castle.LOG.add("c raises it higher");
		raise.call(castle, flag, height + 1);
	}

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = RAISE))
	private void onlyOneFlag(Castle castle, String flag, int height, Operation<Void> raise) {
		if (Castle.LOG.contains(flag)) return;
		raise.call(castle, flag, height);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void afterTheTower(CallbackInfo info) {
		Castle.LOG.add("c is done");
	}
}
