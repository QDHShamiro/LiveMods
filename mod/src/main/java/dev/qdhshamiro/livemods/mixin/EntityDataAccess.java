package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.5 {
import net.minecraft.network.syncher.SynchedEntityData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SynchedEntityData.class)
public interface EntityDataAccess {
	@Accessor("itemsById")
	SynchedEntityData.DataItem<?>[] livemods$items();

	@Mutable
	@Accessor("itemsById")
	void livemods$setItems(SynchedEntityData.DataItem<?>[] items);
}
//?}
