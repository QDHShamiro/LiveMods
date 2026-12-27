package mod.first.mixin;

import mini.game.Game;
import mod.first.First;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Game.class)
abstract class GameMixin {
	@Inject(method = "main", at = @At("HEAD"))
	private static void first(String[] args, CallbackInfo info) {
		First.STEPS.add("head");
	}

	@Inject(method = "main", at = @At("TAIL"))
	private static void last(String[] args, CallbackInfo info) {
		First.STEPS.add("tail");
	}
}
