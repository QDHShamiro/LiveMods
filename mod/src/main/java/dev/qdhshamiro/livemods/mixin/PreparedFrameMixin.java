package dev.qdhshamiro.livemods.mixin;

//? if >=26.4 {
/*import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.logging.LogUtils;

@Mixin(FeatureRenderDispatcher.PreparedFrame.class)
public abstract class PreparedFrameMixin {
	@Shadow
	private FeatureFrameContext context;

	@Shadow
	public abstract void close();

	// A mod has made an error in the middle of the last frame. The game never ended that one and would end itself now.
	@Inject(method = "begin", at = @At("HEAD"))
	private void livemods$endLast(CallbackInfoReturnable<FeatureRenderDispatcher.PreparedFrame> info) {
		if (context == null) return;
		try {
			close();
		} catch (RuntimeException e) {
			LogUtils.getLogger().warn("The last frame was not complete", e);
		}
	}
}
*///?}
