package mod.c.mixin.kinds;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Hammer;
import mini.game.Tool;

@Mixin(Hammer.class)
abstract class HammerMixin extends Tool {
	@Unique
	String kind() {
		return "of iron";
	}

	public synchronized int count() {
		return 100 + super.count();
	}

	@Unique
	private synchronized boolean held(boolean fail) {
		if (fail) throw new IllegalStateException("no");
		return Thread.holdsLock(this);
	}

	@Unique
	private static synchronized boolean heldByClass() {
		return Thread.holdsLock(Hammer.class);
	}

	@Unique
	@SuppressWarnings("removal")
	protected void finalize() {
	}

	@ModifyReturnValue(method = "swing", at = @At("RETURN"))
	private String swung(String text) {
		boolean failed = false;
		try {
			held(true);
		} catch (IllegalStateException expected) {
			failed = true;
		}
		return text + " " + held(false) + " " + heldByClass() + " " + failed + " " + Thread.holdsLock(this);
	}
}
