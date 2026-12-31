package mod.c.mixin.fill;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Weed;

/** Gives a static field its value in the constructor, because the settings of the mod are not there any earlier. */
@Mixin(Weed.class)
abstract class WeedMixin {
	@Unique
	private static String tool;

	@Unique
	private Integer extra;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void readSettings(CallbackInfo info) {
		tool = "a hoe";
		extra = 2;
	}

	@ModifyReturnValue(method = "advice", at = @At("RETURN"))
	private static String advised(String text) {
		return "take " + tool.trim();
	}

	@ModifyReturnValue(method = "height", at = @At("RETURN"))
	private int grown(int height) {
		return height + extra;
	}
}
