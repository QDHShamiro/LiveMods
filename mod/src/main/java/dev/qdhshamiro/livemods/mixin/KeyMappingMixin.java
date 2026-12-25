package dev.qdhshamiro.livemods.mixin;

//? if <1.21.9
//import java.util.Map;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
//? if >=1.21.9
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

	//? if >=1.21.9 {
	//? if >=1.21.11
	@WrapWithCondition(method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILnet/minecraft/client/KeyMapping$Category;I)V",
	//? else
	//@WrapWithCondition(method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILnet/minecraft/client/KeyMapping$Category;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;registerMapping(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V"))
	private boolean livemods$created(KeyMapping mapping, InputConstants.Key key) {
		return ModOwners.isOn(ModOwners.rememberNew(mapping));
	}

	@WrapWithCondition(method = "resetMapping",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;registerMapping(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V"))
	private static boolean livemods$onlyActive(KeyMapping mapping, InputConstants.Key key) {
		return ModOwners.isOn(mapping);
	}
	//?} else {
	/*// first comes the list of all keys, then the one by what the player presses
	@WrapWithCondition(method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILjava/lang/String;)V",
			at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", ordinal = 1))
	private boolean livemods$created(Map<Object, Object> keys, Object key, Object mapping) {
		return ModOwners.isOn(ModOwners.rememberNew((KeyMapping) mapping));
	}

	@WrapWithCondition(method = "resetMapping", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
	private static boolean livemods$onlyActive(Map<Object, Object> keys, Object key, Object mapping) {
		return ModOwners.isOn(mapping);
	}
	*///?}
}
