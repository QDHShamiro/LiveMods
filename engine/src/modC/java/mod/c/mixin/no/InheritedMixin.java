package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Body;
import mini.game.Room;

/** The parent that has the method belongs to Java. */
@Mixin(Room.class)
abstract class InheritedMixin extends Body {
	@Override
	public String toString() {
		return "room";
	}
}
