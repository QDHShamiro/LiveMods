package dev.qdhshamiro.livemods.mixin;

import java.util.Map;

import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What every creature of a kind starts with. */
@Mixin(AttributeSupplier.class)
public interface AttributeSupplierAccess {
	@Accessor("instances")
	Map<Object, AttributeInstance> livemods$attributes();

	@Mutable
	@Accessor("instances")
	void livemods$attributes(Map<Object, AttributeInstance> attributes);
}
