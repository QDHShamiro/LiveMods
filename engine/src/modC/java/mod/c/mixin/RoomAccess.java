package mod.c.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import mini.game.Room;

@Mixin(Room.class)
public interface RoomAccess {
	@Accessor
	int getSize();

	@Accessor
	void setSize(int size);

	@Invoker
	int callSecret(int factor);

	@Accessor
	static int getMade() {
		throw new AssertionError();
	}

	@Invoker("<init>")
	static Room create(String owner) {
		throw new AssertionError();
	}
}
