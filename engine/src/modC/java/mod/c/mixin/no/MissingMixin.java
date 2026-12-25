package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Room;

@Mixin(Room.class)
abstract class MissingMixin {
	@Inject(method = "fromAnotherVersion", at = @At("HEAD"))
	private void missing(CallbackInfo info) {
	}
}
