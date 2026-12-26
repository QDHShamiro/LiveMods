package mod.c.mixin.start;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mini.game.Kitchen;
import mod.c.ModC;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Kitchen.class)
abstract class KitchenMixin {
	@Unique
	private static final String NOTE = "note".trim();
	@Shadow
	@Final
	private static List<String> LOG;
	@Shadow
	@Final
	private static String KNIFE;
	@Shadow
	@Final
	@Mutable
	private static String COOK;

	@Inject(method = "<clinit>", at = @At("HEAD"))
	private static void first(CallbackInfo info) {
		LOG.add("first");
	}

	/** There is a text on the stack at this place. */
	@Inject(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/String;trim()Ljava/lang/String;"))
	private static void between(CallbackInfo info) {
		LOG.add("between");
	}

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void last(CallbackInfo info) {
		LOG.add(NOTE + ' ' + KNIFE);
		COOK = COOK + " and cleo";
	}

	/** Only works after the mod has started. */
	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void needsTheMod(CallbackInfo info) {
		LOG.add(ModC.greeting.trim());
	}

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void neverWorks(CallbackInfo info) {
		throw new IllegalStateException("only at the start");
	}

	@ModifyArg(method = "<clinit>", at = @At(value = "INVOKE", target = "Lmini/game/Kitchen;sharp(Ljava/lang/String;)Ljava/lang/String;"))
	private static String big(String tool) {
		return "big " + tool;
	}

	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/Integer;parseInt(Ljava/lang/String;)I", ordinal = 0))
	private static int more(int burners) {
		return burners + 2;
	}

	/** The game has counted on since then. */
	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/Integer;parseInt(Ljava/lang/String;)I", ordinal = 1))
	private static int guests(int guests) {
		return 100;
	}

	@Redirect(method = "<clinit>", at = @At(value = "NEW", target = "()Ljava/util/HashMap;"))
	private static HashMap<String, Integer> sorted() {
		return new LinkedHashMap<>();
	}

	@ModifyArg(method = "<clinit>", at = @At(value = "INVOKE", target = "Lmini/game/Kitchen;smell(Ljava/util/function/Supplier;)Ljava/util/function/Supplier;"))
	private static Supplier<String> fresh(Supplier<String> of) {
		return () -> "fresh " + of.get();
	}
}
