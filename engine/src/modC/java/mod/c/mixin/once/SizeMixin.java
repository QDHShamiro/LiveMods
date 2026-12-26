package mod.c.mixin.once;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Desk;
import mini.game.Lobby;

/** Nobody knows any more how many it were. */
@Mixin(Lobby.class)
abstract class SizeMixin {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void sized(String name, Desk desk, int size, CallbackInfo info) {
		desk.log.add("size " + size);
	}
}
