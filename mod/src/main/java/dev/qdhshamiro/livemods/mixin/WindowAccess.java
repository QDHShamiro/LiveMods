package dev.qdhshamiro.livemods.mixin;

import com.mojang.blaze3d.platform.Window;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Without it a hidden window never becomes a real full screen. */
@Mixin(Window.class)
public interface WindowAccess {
	@Accessor("actuallyFullscreen")
	void livemods$setActuallyFullscreen(boolean fullscreen);
}
