package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Body;
import mini.game.Room;

@Mixin(Room.class)
abstract class InheritedMixin extends Body {
	@Override
	public int weight() {
		return 50;
	}
}
