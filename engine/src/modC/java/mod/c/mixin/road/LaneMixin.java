package mod.c.mixin.road;

import mini.game.Lane;

import org.spongepowered.asm.mixin.Mixin;

/** The same method once more, for those that are more precise. */
@Mixin(Lane.class)
interface LaneMixin {
	default String modC$width() {
		return "narrow";
	}
}
