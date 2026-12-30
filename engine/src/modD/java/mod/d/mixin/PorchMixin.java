package mod.d.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import mini.game.Porch;

/** Joins last, but its turn is before all others. */
@Mixin(value = Porch.class, priority = 500)
abstract class PorchMixin {
	private static final String JOIN = "Lmini/game/Porch;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;";

	@Unique
	private int guests = 7000;

	@ModifyArg(method = "wrapped", at = @At(value = "INVOKE", target = JOIN), index = 0)
	private String inside(String text) {
		return "d" + text;
	}

	@WrapMethod(method = "wrapped")
	private String around(String text, Operation<String> original) {
		return "d" + original.call(text);
	}

	@WrapOperation(method = "called", at = @At(value = "INVOKE", target = JOIN))
	private String call(String a, String b, Operation<String> original) {
		return "d" + original.call(a, b);
	}

	@ModifyReturnValue(method = "lamps", at = @At("RETURN"))
	private int more(int lamps) {
		return lamps + doubled() / 2;
	}

	@Unique
	private int doubled() {
		return guests * 2;
	}
}
