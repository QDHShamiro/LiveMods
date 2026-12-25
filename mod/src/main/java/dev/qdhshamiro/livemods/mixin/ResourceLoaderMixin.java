package dev.qdhshamiro.livemods.mixin;

import com.llamalad7.mixinextras.sugar.Local;

import net.fabricmc.fabric.impl.resource.ResourceLoaderImpl;

import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.ResourcePart;

@Mixin(value = ResourceLoaderImpl.class, remap = false)
abstract class ResourceLoaderMixin {
	@Shadow
	@Final
	private PackType type;

	@Inject(method = "registerReloader", at = @At("TAIL"))
	private void livemods$added(CallbackInfo info, @Local(argsOnly = true) PreparableReloadListener listener) {
		if (type == PackType.CLIENT_RESOURCES) ResourcePart.added(listener);
	}
}
