package dev.qdhshamiro.livemods.mixin;

import com.mojang.blaze3d.platform.Window;

//? if <26.3
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=26.4
//import org.spongepowered.asm.mixin.injection.Inject;
//? if <26.3
import org.spongepowered.asm.mixin.injection.ModifyArg;
//? if >=26.4
//import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.restart.HiddenWindow;

/** A game that loads next to another one does not get in the way. */
@Mixin(Window.class)
abstract class WindowMixin {
	//? if >=26.4 {
	/*@Inject(method = "show", at = @At("HEAD"), cancellable = true)
	private void livemods$stayHidden(CallbackInfo info) {
		if (HiddenWindow.isHidden()) info.cancel();
	}
	*///?} else if >=26.1 <26.3 {
	/*@ModifyArg(method = "createGlfwWindow", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false), index = 3)
	private static long livemods$hide(long monitor) {
		if (!HiddenWindow.isHidden()) return monitor;
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		return 0;
	}
	*///?} else if <26.1 {
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false), index = 3)
	private long livemods$hide(long monitor) {
		if (!HiddenWindow.isHidden()) return monitor;
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		return 0;
	}
	//?}
}
