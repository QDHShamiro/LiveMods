package mod.c.mixin.name;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Bell;

/** Since 26.1 most mods write no more than the name. */
@Mixin(Bell.class)
abstract class BellMixin {
	@Inject(method = "apply", at = @At("RETURN"), cancellable = true)
	private void louder(String name, CallbackInfoReturnable<String> info) {
		info.setReturnValue(info.getReturnValue() + "!");
	}
}
