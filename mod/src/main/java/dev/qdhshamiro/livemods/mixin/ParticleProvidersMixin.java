package dev.qdhshamiro.livemods.mixin;

//? if >=26.4 {
/*import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;

import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.LateParticles;

@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.particle.ParticleProviderRegistryImpl$DirectParticleProviderRegistry", remap = false)
abstract class ParticleProvidersMixin {
	@SuppressWarnings({"unchecked", "rawtypes"})
	@Inject(method = "register(Lnet/minecraft/core/particles/ParticleType;Lnet/minecraft/client/particle/ParticleProvider;)V", at = @At("HEAD"), cancellable = true)
	private void livemods$wait(ParticleType type, ParticleProvider provider, CallbackInfo info) {
		if (livemods$hasName(type)) return;
		if (LateParticles.wait(() -> ParticleProviderRegistry.getInstance().register(type, provider))) info.cancel();
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	@Inject(method = "register(Lnet/minecraft/core/particles/ParticleType;Lnet/fabricmc/fabric/api/client/particle/v1/ParticleProviderRegistry$PendingParticleProvider;)V", at = @At("HEAD"), cancellable = true)
	private void livemods$wait(ParticleType type, ParticleProviderRegistry.PendingParticleProvider provider, CallbackInfo info) {
		if (livemods$hasName(type)) return;
		if (LateParticles.wait(() -> ParticleProviderRegistry.getInstance().register(type, provider))) info.cancel();
	}

	@org.spongepowered.asm.mixin.Unique
	private static boolean livemods$hasName(ParticleType<?> type) {
		return BuiltInRegistries.PARTICLE_TYPE.getKey(type) != null;
	}
}
*///?}
