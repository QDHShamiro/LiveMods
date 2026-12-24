package mod.b.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Game;

/** Hooks of a second mod in the same places. They have to keep working whatever happens to the first one. */
@Mixin(value = Game.class, priority = 1500)
abstract class NeighbourMixin {
	@ModifyReturnValue(method = {"armor", "damage"}, at = @At("RETURN"))
	private int plusOne(int value) {
		return value + 1;
	}

	@WrapOperation(method = "sharedCall", at = @At(value = "INVOKE", target = "Lmini/game/Game;mix(Ljava/lang/String;JZ)Ljava/lang/String;"))
	private String around(Game game, String a, long b, boolean c, Operation<String> original) {
		return "b(" + original.call(game, a, b, c) + ")";
	}

	@Inject(method = "busy", at = @At("RETURN"), cancellable = true)
	private void busy(CallbackInfoReturnable<String> info) {
		info.setReturnValue(info.getReturnValue() + " b");
	}

	@WrapMethod(method = "wrappedOverwrite")
	private String aroundOverwrite(Operation<String> original) {
		return "b(" + original.call() + ")";
	}
}
