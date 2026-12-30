package mod.c.mixin.taste;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import mini.game.Taste;

/** The new way to give an enum more constants. */
@Mixin(Taste.class)
enum TasteMixin {
	BITTER(0), SALTY(2);

	@Shadow
	TasteMixin(int sugar) {
	}
}
