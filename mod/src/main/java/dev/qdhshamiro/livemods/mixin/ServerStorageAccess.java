package dev.qdhshamiro.livemods.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;

@Mixin(MinecraftServer.class)
public interface ServerStorageAccess {
	@Accessor("storageSource")
	LevelStorageAccess livemods$storage();
}
