package mod.t.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Spoons;

/** Adds to a list that the game keeps to itself. */
@Mixin(Spoons.class)
abstract class SpoonsMixin {
	@Inject(method = "fill", at = @At("TAIL"))
	private static void more(List<String> spoons, CallbackInfo info) {
		spoons.add("soup");
	}
}
