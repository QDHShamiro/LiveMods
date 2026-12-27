package mod.c.mixin.own;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import mini.game.Tap;

@Mixin(Tap.class)
abstract class TapMixin {
	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public static String pour(int cups) {
		return cups + " cups";
	}
}
