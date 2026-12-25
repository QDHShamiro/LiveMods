package mod.c.mixin;

import java.util.ArrayList;
import java.util.List;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Porch;

/** Everything in here is something that mod A has changed already. */
@Mixin(Porch.class)
abstract class PorchMixin {
	private static final String JOIN = "Lmini/game/Porch;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;";

	@Unique
	private static int total = 500;
	@Unique private int guests = 50;
	@Unique private final List<String> seen = new ArrayList<>(List.of("c"));

	@ModifyArg(method = "wrapped", at = @At(value = "INVOKE", target = JOIN), index = 1)
	private String inside(String text) {
		seen.add(text);
		return text + seen.size();
	}

	@WrapMethod(method = "wrapped")
	private String around(String text, Operation<String> original) {
		return "[" + original.call(text) + "]";
	}

	@WrapOperation(method = "called", at = @At(value = "INVOKE", target = JOIN))
	private String call(String a, String b, Operation<String> original) {
		return "(" + original.call(a, b) + ")";
	}

	@WrapOperation(method = "redirected", at = @At(value = "INVOKE", target = JOIN))
	private String redirect(String a, String b, Operation<String> original) {
		return "(" + original.call(a, b) + ")";
	}

	@Inject(method = "lamps", at = @At("RETURN"), cancellable = true)
	private void more(CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(info.getReturnValue() + ++guests + ++total);
	}

	@Inject(method = "title", at = @At("RETURN"), cancellable = true)
	private void longer(CallbackInfoReturnable<String> info) {
		info.setReturnValue(info.getReturnValue() + " c");
	}
}
