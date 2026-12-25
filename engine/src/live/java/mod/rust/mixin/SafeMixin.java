package mod.rust.mixin;

import mini.game.Safe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

/** Mixin has to look for the variables itself, because the game does not say which ones it has. */
@Mixin(Safe.class)
abstract class SafeMixin {
	@Inject(method = "method_8", at = @At("RETURN"), cancellable = true, locals = LocalCapture.CAPTURE_FAILHARD)
	private void rust(CallbackInfoReturnable<String> info, String color) {
		info.setReturnValue("a rusty " + color + " door");
	}
}
