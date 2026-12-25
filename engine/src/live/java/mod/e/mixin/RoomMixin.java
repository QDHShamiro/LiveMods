package mod.e.mixin;

import mini.game.Room;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Room.class)
abstract class RoomMixin {
	@Inject(method = "doors", at = @At("RETURN"), cancellable = true)
	private void moreDoors(CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(info.getReturnValue() + 10);
	}
}
