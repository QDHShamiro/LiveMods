package mod.d.mixin.paint;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "mod.c.Painter", remap = false)
abstract class PainterMixin {
	@ModifyExpressionValue(method = "sign", at = @At(value = "INVOKE", target = "Lmod/c/Marked;mark()Ljava/lang/String;"))
	private static String sign(String text) {
		return text + " by d";
	}
}
