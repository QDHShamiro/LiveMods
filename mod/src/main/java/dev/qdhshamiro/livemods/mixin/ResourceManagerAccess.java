package dev.qdhshamiro.livemods.mixin;

import java.util.List;

import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ReloadableResourceManager.class)
public interface ResourceManagerAccess {
	@Accessor("resources")
	void livemods$use(CloseableResourceManager resources);

	@Accessor("listeners")
	List<PreparableReloadListener> livemods$listeners();
}
