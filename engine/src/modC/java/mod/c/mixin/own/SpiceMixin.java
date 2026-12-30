package mod.c.mixin.own;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Spice;

/** Only Java itself keeps the name that the constructor of an enum gets. */
@Mixin(Spice.class)
abstract class SpiceMixin {
	@Unique
	private String label;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void made(String name, int ordinal, int heat, CallbackInfo info) {
		label = name.charAt(0) + "" + ordinal + heat;
	}

	@ModifyReturnValue(method = "taste", at = @At("RETURN"))
	private String more(String taste) {
		return taste + ' ' + label;
	}
}
