package mod.c.mixin.menu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import mini.game.Room;

/** The test knows it as one that no longer matters when the class has started. */
@Mixin(Room.class)
abstract class OverMixin {
	@Redirect(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/String;trim()Ljava/lang/String;"))
	private static String trim(String kind) {
		return "over";
	}
}
