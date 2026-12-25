package mod.d.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Room;
import mod.d.Deep;

/** Has the same names as the mod before, and also changes what that one added. */
@Mixin(value = Room.class, priority = 1500)
abstract class RoomMixin implements Deep {
	@Unique
	private static int rooms = 90;
	@Unique
	private int count = 40;

	@Override
	public int modD$depth() {
		return count++;
	}

	@ModifyReturnValue(method = "describe", at = @At("RETURN"))
	private String described(String text) {
		return text + " + d" + rooms;
	}

	@ModifyReturnValue(method = "modC$count()I", at = @At("RETURN"), remap = false)
	private int inside(int old) {
		return old + 10000;
	}

	@WrapWithCondition(method = "put", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
	private boolean allowed(List<String> things, Object thing) {
		return !thing.equals("forbidden");
	}

	@ModifyReceiver(method = "clean", at = @At(value = "INVOKE", target = "Ljava/lang/String;trim()Ljava/lang/String;"))
	private String receiver(String thing) {
		return thing.replace('_', ' ');
	}

	@ModifyReturnValue(method = "paint", at = @At("RETURN"))
	private String painted(String text) {
		return modD$name() + " " + new Object() {
			@Override
			public String toString() {
				return text + text;
			}
		};
	}
}
