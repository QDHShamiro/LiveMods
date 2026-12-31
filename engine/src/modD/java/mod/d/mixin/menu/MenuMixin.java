package mod.d.mixin.menu;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Menu;

@Mixin(Menu.class)
abstract class MenuMixin {
	@Shadow
	private static String add(String dish) {
		throw new AssertionError();
	}

	@Inject(method = "<clinit>", at = @At("RETURN"))
	private static void start(CallbackInfo info) {
		add("tea");
	}

	@WrapOperation(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/String;strip()Ljava/lang/String;", ordinal = 0), slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=fresh")))
	private static String note(String text, Operation<String> original) {
		return "d " + original.call(text);
	}

	@WrapOperation(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/String;strip()Ljava/lang/String;", ordinal = 0), slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=cheap")))
	private static String price(String text, Operation<String> original) {
		return "very " + original.call(text);
	}

	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/String;toLowerCase(Ljava/util/Locale;)Ljava/lang/String;"))
	private static String spice(String text) {
		return "much " + text;
	}
}
