package mod.c.mixin.start;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Room;

@Mixin(Room.class)
abstract class RoomMixin {
	@Inject(method = "<clinit>", at = @At("RETURN"))
	private static void start(CallbackInfo info) {
	}
}
