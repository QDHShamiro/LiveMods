package mod.c.mixin.once;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Lobby;

@Mixin(Lobby.class)
abstract class ChairsMixin {
	@Shadow
	public int chairs;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void ready(CallbackInfo info) {
		Runnable more = () -> chairs = 8;
		more.run();
	}
}
