package mod.plugin.more;

import mini.game.Kettle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Kettle.class)
abstract class KettleMixin {
	@Inject(method = "describe", at = @At("RETURN"), cancellable = true)
	private void whistle(CallbackInfoReturnable<String> info) {
		info.setReturnValue("whistling " + info.getReturnValue());
	}
}
