package dev.qdhshamiro.livemods.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

import org.spongepowered.asm.mixin.Mixin;

import dev.qdhshamiro.livemods.part.ResourcePart;

/** The particles of a new mod have no pictures until the loading screen is over, and most of them fail without. Those do not show up. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
	@WrapMethod(method = "makeParticle")
	private Particle livemods$waitForPictures(ParticleOptions particle, double x, double y, double z, double speedX, double speedY, double speedZ, Operation<Particle> original) {
		try {
			return original.call(particle, x, y, z, speedX, speedY, speedZ);
		} catch (NullPointerException e) {
			if (ResourcePart.isLoading()) return null;
			throw e;
		}
	}
}
