package dev.qdhshamiro.livemods.mixin;

import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.ReloadableResourceManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ReloadableResourceManager.class)
public interface ResourceManagerAccess {
	@Accessor("resources")
	void livemods$use(CloseableResourceManager resources);
}
