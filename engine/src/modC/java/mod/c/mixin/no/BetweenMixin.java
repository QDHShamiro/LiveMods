package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Hut;
import mini.game.Shed;

/** {@link Shed#empty()} asks for the method of its parent, and for a hut Java would give it this one. */
@Mixin(Hut.class)
abstract class BetweenMixin extends Shed {
	@Override
	public int weight() {
		return 50;
	}
}
