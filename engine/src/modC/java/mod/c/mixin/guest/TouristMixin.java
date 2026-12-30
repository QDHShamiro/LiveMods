package mod.c.mixin.guest;

import mini.game.Tourist;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fills a field that the mixin of the parent brings. */
@Mixin(Tourist.class)
abstract class TouristMixin extends GuestMixin {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void likesIt(CallbackInfo info) {
		mood = "happy";
	}

	@ModifyReturnValue(method = "tell", at = @At("RETURN"))
	private String inMood(String text) {
		return mood + ' ' + text;
	}
}
