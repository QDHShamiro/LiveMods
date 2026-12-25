package mod.c.mixin.no;

import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Room;

/** Its inner class calls a method that the loaded class does not have. */
@Mixin(Room.class)
abstract class InnerMixin {
	@Unique
	private String added() {
		return "added";
	}

	@ModifyReturnValue(method = "describe", at = @At("RETURN"))
	private String described(String text) {
		return text + new Supplier<String>() {
			@Override
			public String get() {
				return added();
			}
		}.get();
	}
}
