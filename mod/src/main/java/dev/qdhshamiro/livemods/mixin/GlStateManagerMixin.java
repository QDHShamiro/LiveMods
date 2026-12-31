package dev.qdhshamiro.livemods.mixin;

//? if >=26.4 {
/*import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

// The game remembers what is in each place for a texture, and makes the list for that only once. Shader mods like Iris use
// more places than the game itself, so a list from before them would be too short. One of them that is there from the
// start has made room already, it has to come first.
@Mixin(value = GlStateManager.class, priority = 2000)
abstract class GlStateManagerMixin {
	@ModifyConstant(method = "<init>", constant = @Constant(intValue = 12), require = 0)
	private int livemods$makeRoom(int places) {
		return 128;
	}
}
*///?}
