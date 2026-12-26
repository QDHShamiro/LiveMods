package mod.c.mixin.drum;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Drum;

/** Two mods have a field with this name, but never at the same time. */
@Mixin(Drum.class)
abstract class DrumMixin {
	private final StringBuilder sound = new StringBuilder("c");

	@ModifyReturnValue(method = "hit", at = @At("RETURN"))
	private String louder(String text) {
		return text + sound.append('c');
	}
}
