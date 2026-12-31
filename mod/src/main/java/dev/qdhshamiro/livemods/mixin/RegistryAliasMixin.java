package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.2 {
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.Identifier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.logging.LogUtils;

import org.spongepowered.asm.mixin.Mixin;

import dev.qdhshamiro.livemods.part.WorldRegistries;

/** Fabric API adds the method. Mods give the lists of a world other names whenever it reads them, and an open world already has those. */
@Mixin(value = MappedRegistry.class, priority = 1500)
abstract class RegistryAliasMixin {
	@WrapMethod(method = "addAlias", remap = false, require = 0, expect = 0)
	private void livemods$knowsAlias(Identifier old, Identifier next, Operation<Void> add) {
		try {
			add.call(old, next);
		} catch (IllegalArgumentException e) {
			if (!((WorldRegistries.Reopened) this).livemods$isOpenAgain()) throw e;
			LogUtils.getLogger().info("The open world keeps the names it has: {}", e.getMessage());
		}
	}
}
//?}
