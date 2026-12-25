package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.4 <1.21.6 {
/*import java.util.function.Function;

import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;
import net.fabricmc.fabric.api.client.rendering.v1.LayeredDrawerWrapper;
import net.fabricmc.fabric.impl.client.rendering.LayeredDrawerWrapperImpl;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qdhshamiro.livemods.part.LayerSwitch;

@Mixin(value = LayeredDrawerWrapperImpl.class, remap = false)
abstract class HudLayersMixin {
	@Shadow
	public abstract LayeredDrawerWrapper replaceLayer(Identifier id, Function<IdentifiedLayer, IdentifiedLayer> replacer);

	@ModifyVariable(method = {"addLayer", "attachLayerBefore", "attachLayerAfter"}, at = @At("HEAD"), argsOnly = true)
	private IdentifiedLayer livemods$added(IdentifiedLayer layer) {
		return LayerSwitch.added(layer);
	}

	@ModifyVariable(method = "replaceLayer", at = @At("HEAD"), argsOnly = true)
	private Function<IdentifiedLayer, IdentifiedLayer> livemods$replaced(Function<IdentifiedLayer, IdentifiedLayer> replacer) {
		return LayerSwitch.replacing(replacer);
	}

	// a layer that is really gone could not come back
	@Inject(method = "removeLayer", at = @At("HEAD"), cancellable = true)
	private void livemods$removed(Identifier id, CallbackInfoReturnable<LayeredDrawerWrapper> info) {
		info.setReturnValue(replaceLayer(id, LayerSwitch.removing()));
	}
}
*///?}
