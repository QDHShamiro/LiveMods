package dev.qdhshamiro.livemods.mixin;

import net.minecraft.core.Holder;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For {@link MappedRegistryMixin}. */
@Mixin(Holder.Reference.class)
interface HolderAccess {
	@Invoker("bindValue")
	void livemods$bindValue(Object value);
}
