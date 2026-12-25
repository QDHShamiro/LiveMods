package dev.qdhshamiro.livemods.mixin;

import java.nio.file.Path;
import java.util.List;

import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.menu.Entrances;

@Mixin(Screen.class)
abstract class ScreenMixin {
	/** Screens with an own use for files do not come here. */
	@Inject(method = "onFilesDrop", at = @At("HEAD"), cancellable = true)
	private void livemods$takeMods(List<Path> files, CallbackInfo info) {
		if (Entrances.drop((Screen) (Object) this, files)) info.cancel();
	}
}
