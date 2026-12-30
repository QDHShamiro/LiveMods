package dev.qdhshamiro.livemods.mixin;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qdhshamiro.livemods.part.SectionCounts;

/** Counts again when a mod is back that counts more than the game, see {@link SectionCounts}. */
@Mixin(value = LevelChunkSection.class, priority = 1)
abstract class LevelChunkSectionMixin {
	@Unique
	private int livemods$counted = SectionCounts.stamp();

	@Shadow
	public abstract void recalcBlockCounts();

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
	private void livemods$beforeChange(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> info) {
		livemods$count();
	}

	@Inject(method = "isRandomlyTicking", at = @At("HEAD"))
	private void livemods$beforeTick(CallbackInfoReturnable<Boolean> info) {
		livemods$count();
	}

	@Unique
	private void livemods$count() {
		int stamp = SectionCounts.stamp();
		if (livemods$counted == stamp) return;
		livemods$counted = stamp;
		recalcBlockCounts();
	}
}
