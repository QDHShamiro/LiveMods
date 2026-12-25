package mod.s.mixin;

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

import mini.game.Lantern;

/** Has something better than the oil, so it saves the memory. */
@Mixin(Lantern.class)
abstract class LanternMixin {
	@Shadow
	private static int[] sines;
	@Shadow
	private static int[] cosines;
	@Shadow
	@Final
	@Mutable
	private List<String> oil;
	@Shadow
	private String glass;
	@Unique
	private String spare = "spare";

	@Inject(method = "<clinit>", at = @At("RETURN"))
	private static void noSines(CallbackInfo info) {
		sines = null;
	}

	@Inject(method = "<clinit>", at = @At("RETURN"))
	private static void noCosines(CallbackInfo info) {
		empty();
	}

	@Unique
	private static void empty() {
		cosines = null;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void noOil(CallbackInfo info) {
		oil = null;
	}

	@Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lmini/game/Lantern;fresh(Ljava/lang/String;)Ljava/util/List;", ordinal = 0))
	private List<String> noWick(String text) {
		return null;
	}

	/** Harmless, because the normal game keeps what it has. */
	@Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lmini/game/Lantern;fresh(Ljava/lang/String;)Ljava/util/List;", ordinal = 1))
	private List<String> onlyNowAndThen(String text) {
		return text.isEmpty() ? null : List.of(text);
	}

	/** This one is harmless, nobody misses anything. */
	@Inject(method = "<init>", at = @At("RETURN"))
	private void harmless(CallbackInfo info) {
		spare = null;
		glass = "green";
	}

	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public String shine() {
		return "electric" + (spare == null ? "" : spare);
	}
}
