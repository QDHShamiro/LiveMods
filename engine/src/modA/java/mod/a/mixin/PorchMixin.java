package mod.a.mixin;

import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Porch;
import mod.a.Guests;

@Mixin(Porch.class)
abstract class PorchMixin implements Guests {
	private static final String JOIN = "Lmini/game/Porch;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;";

	@Unique
	private static int total = 100;
	@Unique
	private int guests = 3;

	@Inject(method = "<init>(I)V", at = @At("RETURN"))
	private void made(int lamps, CallbackInfo info) {
		guests += 10;
	}

	@Inject(method = "lamps", at = @At("HEAD"))
	private void looked(CallbackInfoReturnable<Integer> info) {
		guests++;
		total++;
	}

	@WrapMethod(method = "wrapped")
	private String around(String text, Operation<String> original) {
		return "{" + original.call(text) + "}";
	}

	@WrapOperation(method = "called", at = @At(value = "INVOKE", target = JOIN))
	private String call(String a, String b, Operation<String> original, @Local(argsOnly = true) String text) {
		return "<" + original.call(a, b) + ">";
	}

	@Redirect(method = "redirected", at = @At(value = "INVOKE", target = JOIN))
	private String instead(String a, String b) {
		Supplier<String> text = () -> "no " + b;
		return text.get();
	}

	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public String title() {
		return "a porch";
	}

	@Unique
	private int doubled() {
		return guests * 2;
	}

	@Override
	public int modA$guests() {
		return doubled() / 2;
	}

	@Override
	public int modA$total() {
		return total;
	}
}
