package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.6 {
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//?}

//? if >=26.3 {
/*@Mixin(com.mojang.renderpearl.frontend.FrontendRenderPass.class)
*///?} else if >=26.1 {
/*@Mixin(com.mojang.blaze3d.systems.RenderPass.class)
*///?} else if >=1.21.6 {
@Mixin(com.mojang.blaze3d.opengl.GlRenderPass.class)
//?}
//? if >=1.21.6 {
abstract class RenderPassMixin {
	@Shadow
	protected int pushedDebugGroups;

	@Shadow
	public abstract void popDebugGroup();

	/** A mod that fails while it draws leaves its groups open. The game refuses to end such a picture and could never draw again. */
	@Inject(method = "close", at = @At("HEAD"))
	private void livemods$endGroups(CallbackInfo info) {
		while (pushedDebugGroups > 0) popDebugGroup();
	}
}
//?}
