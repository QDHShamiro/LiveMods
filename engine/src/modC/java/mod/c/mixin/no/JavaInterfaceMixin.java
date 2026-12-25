package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Room;

@Mixin(Room.class)
abstract class JavaInterfaceMixin implements Runnable {
	@Override
	public void run() {
	}
}
