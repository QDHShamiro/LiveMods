package dev.qdhshamiro.livemods.mixin;

import java.util.List;

import net.minecraft.core.HolderSet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For {@link MappedRegistryMixin}. */
@Mixin(HolderSet.Named.class)
interface TagAccess {
	/** @return null if no data pack has said yet what is in it */
	@Accessor("contents")
	List<?> livemods$contents();

	@Invoker("bind")
	void livemods$bind(List<?> contents);
}
