package mod.c.mixin.heir;

import java.util.function.IntSupplier;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Body;
import mini.game.Room;

/** The room has no such method, and the game calls the one of its parent. */
@Mixin(Room.class)
abstract class RoomMixin extends Body {
	@Override
	public int weight() {
		// its class has to come along, although this mod only joins at the second look
		IntSupplier bed = new IntSupplier() {
			@Override
			public int getAsInt() {
				return 50;
			}
		};
		return super.weight() + bed.getAsInt();
	}
}
