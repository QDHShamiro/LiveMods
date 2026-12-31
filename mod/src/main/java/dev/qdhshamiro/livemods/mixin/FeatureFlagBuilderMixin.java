package dev.qdhshamiro.livemods.mixin;

//? if >=1.19.3 {
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.flag.FeatureFlagRegistry;
import net.minecraft.world.flag.FeatureFlagUniverse;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Some mods hook into the place where the game makes its feature flags, so that runs once more for them. All blocks have
 * the old flags, and the game only takes flags together that belong to the same universe.
 */
@Mixin(FeatureFlagRegistry.Builder.class)
abstract class FeatureFlagBuilderMixin {
	@Unique
	private static final Map<String, FeatureFlagUniverse> LIVEMODS$FIRST = new ConcurrentHashMap<>();

	@ModifyExpressionValue(method = "<init>", at = @At(value = "NEW", target = "net/minecraft/world/flag/FeatureFlagUniverse"))
	private FeatureFlagUniverse livemods$goOn(FeatureFlagUniverse fresh) {
		FeatureFlagUniverse first = LIVEMODS$FIRST.putIfAbsent(fresh.toString(), fresh);
		return first == null ? fresh : first;
	}
}
//?}
