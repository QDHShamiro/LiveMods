package dev.qdhshamiro.livemods.mixin;

//? if >=26.4 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The game remembers what is in each place for a texture, and makes the list for that only once. Shader mods like Iris use
// more places than the game itself, so a list from before them would be too short. This leaves the
// number where it is, because Iris looks for it, too.
@Mixin(GlStateManager.class)
abstract class GlStateManagerMixin {
	@ModifyExpressionValue(method = "<init>", at = @At(value = "CONSTANT", args = "intValue=12"), require = 0)
	private int livemods$makeRoom(int places) {
		return Math.max(places, 128);
	}
}
*///?}
