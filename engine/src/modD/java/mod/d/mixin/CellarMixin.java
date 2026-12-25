package mod.d.mixin;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Cellar;
import mod.d.Deep;

@Mixin(Cellar.class)
abstract class CellarMixin implements Deep {
	@Override
	public int modD$depth() {
		return -1;
	}

	@Override
	public String modD$name() {
		return Deep.super.modD$name() + "er";
	}
}
