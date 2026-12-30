package mod.c.mixin.value;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import mini.game.Spice;

@Mixin(Spice.class)
enum SpiceMixin {
	CHILI(9);

	@Shadow
	SpiceMixin(int heat) {
	}
}
