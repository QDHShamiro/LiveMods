package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.6 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.fabricmc.fabric.impl.client.rendering.hud.HudElementRegistryImpl;
import net.fabricmc.fabric.impl.client.rendering.hud.HudLayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.part.HudSwitch;

@Mixin(value = HudElementRegistryImpl.RootLayer.class, remap = false)
abstract class HudRootLayerMixin {
	@ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/fabricmc/fabric/impl/client/rendering/hud/HudLayer;isRemoved()Z"))
	private boolean livemods$isRemoved(boolean removed, @Local HudLayer layer) {
		return removed && HudSwitch.isRemoved(layer.id());
	}
}
//?}
