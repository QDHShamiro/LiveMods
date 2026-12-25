package mod.c.mixin.heir;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Body;
import mini.game.Room;

/** The room has no such method, and the game calls the one of its parent. */
@Mixin(Room.class)
abstract class RoomMixin extends Body {
	@Override
	public int weight() {
		return super.weight() + 50;
	}
}
