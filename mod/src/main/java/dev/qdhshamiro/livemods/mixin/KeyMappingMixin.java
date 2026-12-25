package dev.qdhshamiro.livemods.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import dev.qdhshamiro.livemods.part.KeyPart;

@Mixin(KeyMapping.class)
abstract class KeyMappingMixin implements KeyPart.Releasable {
	@Shadow
	protected abstract void release();

	@Override
	public void livemods$release() {
		release();
	}

	@WrapWithCondition(method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILnet/minecraft/client/KeyMapping$Category;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;registerMapping(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V"))
	private boolean livemods$created(KeyMapping mapping, InputConstants.Key key) {
		return ModOwners.isOn(ModOwners.remember(mapping));
	}

	@WrapWithCondition(method = "resetMapping",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;registerMapping(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V"))
	private static boolean livemods$onlyActive(KeyMapping mapping, InputConstants.Key key) {
		return ModOwners.isOn(mapping);
	}
}
