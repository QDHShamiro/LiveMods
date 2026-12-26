package dev.qdhshamiro.livemods.mixin;

import net.minecraft.core.Holder;
//? if <1.19.3
//import net.minecraft.resources.ResourceKey;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** For {@link MappedRegistryMixin}. */
@Mixin(Holder.Reference.class)
interface HolderAccess {
	//? if >=1.19.3 {
	@Invoker("bindValue")
	void livemods$bindValue(Object value);
	//?} else {
	/*@Invoker("bind")
	void livemods$bind(ResourceKey<?> key, Object value);
	*///?}
}
