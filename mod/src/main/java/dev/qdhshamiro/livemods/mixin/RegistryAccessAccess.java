package dev.qdhshamiro.livemods.mixin;

import java.util.Map;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A new mod can bring a list of its own into an open world. */
@Mixin(RegistryAccess.ImmutableRegistryAccess.class)
public interface RegistryAccessAccess {
	@Mutable
	@Accessor("registries")
	void livemods$use(Map<? extends ResourceKey<? extends Registry<?>>, ? extends Registry<?>> registries);
}
