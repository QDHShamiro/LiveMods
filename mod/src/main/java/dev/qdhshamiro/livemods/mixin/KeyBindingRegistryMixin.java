package dev.qdhshamiro.livemods.mixin;

//? if >=1.19.4 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl;

import net.minecraft.client.Options;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.engine.load.LiveLoader;

@Mixin(value = KeyBindingRegistryImpl.class, remap = false)
abstract class KeyBindingRegistryMixin {
	/** Fabric takes no keys once the options are there. For a new mod they are not, {@code KeyPart} adds its keys to them. */
	@ModifyExpressionValue(method = "registerKeyBinding", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;options:Lnet/minecraft/client/Options;", remap = true))
	private static Options livemods$late(Options options) {
		return LiveLoader.isStarting() ? null : options;
	}
}
//?}
