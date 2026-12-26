package mod.c.mixin.start;

import mini.game.Kitchen;
import mod.c.Resizable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Kitchen.Pan.class)
abstract class PanMixin implements Resizable {
	@Shadow
	@Final
	@Mutable
	private int size;

	@Override
	public void modC$resize(int size) {
		this.size = size;
	}
}
