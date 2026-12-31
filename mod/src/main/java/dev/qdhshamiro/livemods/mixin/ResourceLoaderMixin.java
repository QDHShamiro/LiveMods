package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.9 {
import java.util.Map;

import com.llamalad7.mixinextras.sugar.Local;

import net.fabricmc.fabric.impl.resource.ResourceLoaderImpl;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.part.ResourcePart;

@Mixin(value = ResourceLoaderImpl.class, remap = false)
abstract class ResourceLoaderMixin {
	@Shadow
	@Final
	private PackType type;
	@Shadow
	@Final
	private Map<Identifier, PreparableReloadListener> addedReloaders;

	/** A newer copy of a library runs beside the old one, and both of them read their files. Fabric takes each name once. */
	@ModifyVariable(method = "registerReloader", at = @At("HEAD"), argsOnly = true)
	private Identifier livemods$ownName(Identifier name, @Local(argsOnly = true) PreparableReloadListener listener) {
		PreparableReloadListener other = addedReloaders.get(name);
		if (other == null || other.getClass() == listener.getClass() || !LiveLoader.isStarting()) return name;
		Identifier own = name;
		for (int i = 2; addedReloaders.containsKey(own); i++) own = name.withSuffix("_" + i);
		return own;
	}

	@Inject(method = "registerReloader", at = @At("TAIL"))
	private void livemods$added(CallbackInfo info, @Local(argsOnly = true) PreparableReloadListener listener) {
		if (type == PackType.CLIENT_RESOURCES) ResourcePart.added(listener);
	}
}
//?} else {
/*import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.impl.resource.loader.ResourceManagerHelperImpl;

import net.minecraft.server.packs.PackType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.ResourcePart;

@Mixin(value = ResourceManagerHelperImpl.class, remap = false)
abstract class ResourceLoaderMixin {
	@Inject(method = "registerReloadListener(Lnet/fabricmc/fabric/api/resource/IdentifiableResourceReloadListener;)V", at = @At("TAIL"))
	private void livemods$added(IdentifiableResourceReloadListener listener, CallbackInfo info) {
		if ((Object) this == ResourceManagerHelperImpl.get(PackType.CLIENT_RESOURCES)) ResourcePart.added(listener);
	}
}
*///?}
