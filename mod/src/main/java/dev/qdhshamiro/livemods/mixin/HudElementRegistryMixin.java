package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.6 {
import java.util.function.Function;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.impl.client.rendering.hud.HudElementRegistryImpl;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.HudSwitch;

@Mixin(value = HudElementRegistryImpl.class, remap = false)
abstract class HudElementRegistryMixin {
	@ModifyVariable(method = {"addFirst", "addLast", "attachElementBefore", "attachElementAfter"}, at = @At("HEAD"), argsOnly = true)
	private static HudElement livemods$added(HudElement element) {
		return HudSwitch.added(element);
	}

	@ModifyVariable(method = "replaceElement", at = @At("HEAD"), argsOnly = true)
	private static Function<HudElement, HudElement> livemods$replaced(Function<HudElement, HudElement> replacer) {
		return HudSwitch.replacing(replacer);
	}

	@Inject(method = {"addFirst", "addLast"}, at = @At("TAIL"))
	private static void livemods$named(Identifier id, HudElement element, CallbackInfo info) {
		HudSwitch.named(id);
	}

	@Inject(method = {"attachElementBefore", "attachElementAfter"}, at = @At("TAIL"))
	private static void livemods$attached(Identifier other, Identifier id, HudElement element, CallbackInfo info) {
		HudSwitch.named(id);
	}

	@Inject(method = "removeElement", at = @At("HEAD"))
	private static void livemods$removed(Identifier id, CallbackInfo info) {
		HudSwitch.removing(id);
	}
}
//?}
