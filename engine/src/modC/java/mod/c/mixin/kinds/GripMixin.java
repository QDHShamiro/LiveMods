package mod.c.mixin.kinds;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Hammer;

/** The parent's grip is final. It does not say {@code extends Tool}, so that javac does not mind. */
@Mixin(Hammer.class)
abstract class GripMixin {
	public String grip() {
		return "soft grip";
	}
}
