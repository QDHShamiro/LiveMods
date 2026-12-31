package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.3 {
import java.util.function.Function;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import it.unimi.dsi.fastutil.objects.Reference2ReferenceMap;

import net.fabricmc.fabric.impl.client.rendering.ColorResolverRegistryImpl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.sugar.Local;

import dev.qdhshamiro.livemods.part.LateColors;

/** A world only knows the colors of blocks, like the one of grass, that were there when it opened. New mods bring more. */
@Mixin(value = ColorResolverRegistryImpl.class, remap = false)
abstract class ColorResolverRegistryMixin {
	@ModifyReturnValue(method = "createCustomCacheMap", at = @At("RETURN"))
	private static Reference2ReferenceMap<?, ?> livemods$late(Reference2ReferenceMap<?, ?> known, @Local(argsOnly = true) Function<?, ?> maker) {
		return LateColors.of(known, maker);
	}
}
//?}
