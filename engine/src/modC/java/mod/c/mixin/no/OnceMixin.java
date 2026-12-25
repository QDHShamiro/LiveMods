package mod.c.mixin.no;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Lobby;

/** Too late for a value that the game needs only once. */
@Mixin(Lobby.class)
abstract class OnceMixin {
	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/String;trim()Ljava/lang/String;"))
	private String named(String name) {
		return name + "!";
	}
}
