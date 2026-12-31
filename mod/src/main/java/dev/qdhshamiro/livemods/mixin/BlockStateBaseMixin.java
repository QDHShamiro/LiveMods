package dev.qdhshamiro.livemods.mixin;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.LateRegistries;

/** The blocks of a mod that joins late are asked for their shape when all of them are there. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Shadow
	protected abstract BlockState asState();

	@Inject(method = "initCache", at = @At("HEAD"), cancellable = true)
	private void livemods$waits(CallbackInfo info) {
		if (LateRegistries.waits(asState())) info.cancel();
	}
}
