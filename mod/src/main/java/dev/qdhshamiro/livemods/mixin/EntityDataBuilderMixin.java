package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.5 {
import net.minecraft.network.syncher.SynchedEntityData;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qdhshamiro.livemods.part.EntityData;

/** The game does not allow a number without a value. */
@Mixin(SynchedEntityData.Builder.class)
abstract class EntityDataBuilderMixin {
	@Shadow
	@Final
	private SynchedEntityData.DataItem<?>[] itemsById;

	@Inject(method = "build", at = @At("HEAD"))
	private void livemods$fill(CallbackInfoReturnable<SynchedEntityData> info) {
		EntityData.fillGaps(itemsById);
	}
}
//?}
