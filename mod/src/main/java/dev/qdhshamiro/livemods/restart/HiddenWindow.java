package dev.qdhshamiro.livemods.restart;

import com.mojang.blaze3d.platform.Window;

//? if >=1.20 <26.3
import org.lwjgl.glfw.GLFW;

import dev.qdhshamiro.livemods.engine.restart.SecondGame;
//? if >=1.20 <26.3
import dev.qdhshamiro.livemods.mixin.WindowAccess;

/** Nobody sees the window of a {@link SecondGame} before it takes over. */
public final class HiddenWindow {
	private static boolean hidden = SecondGame.isSecond();

	private HiddenWindow() {
	}

	public static boolean isHidden() {
		return hidden;
	}

	static void show(Window window) {
		if (!hidden) return;
		hidden = false;
		//? if >=26.4 {
		/*window.show();
		*///?} else if >=1.20 <26.3 {
		GLFW.glfwShowWindow(handle(window));
		GLFW.glfwFocusWindow(handle(window));
		// a full screen cannot be hidden, so the window only thinks that it is one
		if (window.isFullscreen()) ((WindowAccess) (Object) window).livemods$setActuallyFullscreen(false);
		//?}
	}

	private static long handle(Window window) {
		//? if >=1.21.9
		return window.handle();
		//? else
		//return window.getWindow();
	}
}
