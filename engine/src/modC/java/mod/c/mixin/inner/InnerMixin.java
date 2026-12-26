package mod.c.mixin.inner;

import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Room;

/** Its inner classes use private parts of the loaded class and what the mixin adds, and keep their own parts private. */
@Mixin(Room.class)
abstract class InnerMixin {
	@Shadow
	private int size;
	@Unique
	private int extra = 7;

	@Shadow
	private String clean(String thing) {
		throw new AssertionError();
	}

	@Unique
	private String added() {
		return "added";
	}

	@ModifyReturnValue(method = "paint", at = @At("RETURN"))
	private String painted(String text) {
		var tally = new Object() {
			private int count = 3;
		};
		tally.count++;
		Supplier<String> parts = new Supplier<String>() {
			private final String mark = ":";

			@Override
			public String get() {
				size++;
				return mark + added() + size + extra + clean(" x ");
			}
		};
		return text + parts.get() + tally.count;
	}
}
