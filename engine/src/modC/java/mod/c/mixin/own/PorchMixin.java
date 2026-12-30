package mod.c.mixin.own;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import mini.game.Porch;

/** Mod A has the same place already. */
@Mixin(Porch.class)
abstract class PorchMixin {
	@Redirect(method = "redirected", at = @At(value = "INVOKE", target = "Lmini/game/Porch;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"))
	private String late(String a, String b) {
		return "late " + b;
	}
}
