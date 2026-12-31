package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.5 {
import net.minecraft.network.syncher.SynchedEntityData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SynchedEntityData.Builder.class)
public interface EntityDataBuilderAccess {
	@Accessor("itemsById")
	SynchedEntityData.DataItem<?>[] livemods$items();
}
//?}
