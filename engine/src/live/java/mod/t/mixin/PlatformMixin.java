package mod.t.mixin;

import mod.t.Platform;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(Platform.class)
abstract class PlatformMixin {
	/** @reason this loader @author nobody */
	@Overwrite
	public static String name() {
		return "fabric";
	}
}
