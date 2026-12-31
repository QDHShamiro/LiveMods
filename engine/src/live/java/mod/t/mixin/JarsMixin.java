package mod.t.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Jars;

/** Adds to a list that the game hands to the method. */
@Mixin(Jars.class)
abstract class JarsMixin {
	@Inject(method = "fill", at = @At("TAIL"))
	private static void more(List<String> jars, CallbackInfo info) {
		jars.add("honey");
	}
}
