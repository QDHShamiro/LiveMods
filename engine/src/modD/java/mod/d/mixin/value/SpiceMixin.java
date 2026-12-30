package mod.d.mixin.value;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import mini.game.Spice;

@Mixin(Spice.class)
enum SpiceMixin {
	MINT(0), CURRY(5);

	@Shadow
	SpiceMixin(int heat) {
	}
}
