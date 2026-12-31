package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.5 {
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityAccess {
	@Invoker("defineSynchedData")
	void livemods$define(SynchedEntityData.Builder builder);
}
//?}
