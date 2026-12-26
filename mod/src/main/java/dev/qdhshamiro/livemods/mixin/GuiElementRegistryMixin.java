package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.6 {
import java.util.List;
import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.fabricmc.fabric.impl.client.rendering.SpecialGuiElementRegistryImpl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
//?}
//? if >=1.21.6 <26.2
import net.minecraft.client.renderer.MultiBufferSource;
//? if >=1.21.9 <26.2
import net.minecraft.client.renderer.SubmitNodeCollector;
//? if >=1.21.6 {

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric takes nobody who draws things into menus once the game has started. For a new mod it starts again. */
@Mixin(value = SpecialGuiElementRegistryImpl.class, remap = false)
abstract class GuiElementRegistryMixin {
	/** What Fabric did when the menus of the game were ready. */
	@Unique
	private static Runnable livemods$start;
//?}

	//? if >=1.21.6 <1.21.9 {
	/*@Inject(method = "onReady", at = @At("HEAD"))
	private static void livemods$ready(Minecraft client, MultiBufferSource.BufferSource buffers, Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> all, CallbackInfo info) {
		if (livemods$start == null) livemods$start = () -> SpecialGuiElementRegistryImpl.onReady(client, buffers, all);
	}
	*///?} else if >=1.21.9 <26.2 {
	@Inject(method = "onReady", at = @At("HEAD"))
	private static void livemods$ready(Minecraft client, MultiBufferSource.BufferSource buffers, SubmitNodeCollector nodes, Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> all, CallbackInfo info) {
		if (livemods$start == null) livemods$start = () -> SpecialGuiElementRegistryImpl.onReady(client, buffers, nodes, all);
	}
	//?} else if >=26.2 {
	/*@Inject(method = "onReady", at = @At("HEAD"))
	private static void livemods$ready(Minecraft client, Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> all, CallbackInfo info) {
		if (livemods$start == null) livemods$start = () -> SpecialGuiElementRegistryImpl.onReady(client, all);
	}
	*///?}

//? if >=1.21.6 {
	/** Fabric API for 1.21.6 and 1.21.7 never closes, so it has nothing like that. */
	@ModifyExpressionValue(method = "register", at = @At(value = "FIELD", target = "Lnet/fabricmc/fabric/impl/client/rendering/SpecialGuiElementRegistryImpl;frozen:Z"), require = 0)
	private static boolean livemods$isClosed(boolean closed) {
		return false;
	}

	@WrapOperation(method = "register", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"), require = 0)
	private static boolean livemods$late(List<Object> factories, Object factory, Operation<Boolean> add) {
		if (livemods$start == null) return add.call(factories, factory);
		// the others are in use, they must not be made again
		List<Object> others = List.copyOf(factories);
		factories.clear();
		factories.add(factory);
		try {
			livemods$start.run();
		} finally {
			factories.addAll(0, others);
		}
		return true;
	}
}
//?}
