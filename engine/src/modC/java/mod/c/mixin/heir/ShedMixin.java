package mod.c.mixin.heir;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Named;
import mini.game.Shed;

@Mixin(Shed.class)
abstract class ShedMixin implements Named {
	@Override
	public String label() {
		return Named.super.label() + " but a shed";
	}
}
