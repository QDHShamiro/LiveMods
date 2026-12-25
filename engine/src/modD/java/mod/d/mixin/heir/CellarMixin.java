package mod.d.mixin.heir;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Cellar;
import mini.game.Room;

/** Builds on what another late mod gave to the parent. */
@Mixin(Cellar.class)
abstract class CellarMixin extends Room {
	@Override
	public int weight() {
		return super.weight() + 100;
	}
}
