package mod.c.mixin.take;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Lamp;

/** Has something better, so it saves the memory. */
@Mixin(Lamp.class)
abstract class LampMixin {
	@Shadow
	private static int[] sines;
	@Shadow
	@Final
	@Mutable
	private List<String> oil;
	@Unique
	private String power = "electric";

	@Inject(method = "<clinit>", at = @At("RETURN"))
	private static void noSines(CallbackInfo info) {
		sines = null;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void noOil(CallbackInfo info) {
		empty();
	}

	@Unique
	private void empty() {
		oil = null;
	}

	@Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lmini/game/Lamp;fresh(Ljava/lang/String;)Ljava/util/List;"))
	private List<String> noWick(String text) {
		return null;
	}

	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public String shine() {
		return power;
	}
}
