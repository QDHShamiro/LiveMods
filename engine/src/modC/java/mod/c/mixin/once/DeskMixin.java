package mod.c.mixin.once;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.util.List;

import mini.game.Desk;

@Mixin(Desk.class)
abstract class DeskMixin {
	@Shadow
	@Final
	public List<String> log;
	@Shadow
	public int drawers;

	@Inject(method = "<init>", at = @At("RETURN"), locals = LocalCapture.CAPTURE_FAILHARD)
	private void ready(CallbackInfo info) {
		log.add("desk");
		drawers *= 2;
	}
}
