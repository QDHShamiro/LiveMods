package mod.c.mixin.start;

import java.util.Arrays;

import mini.game.Kitchen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Kitchen.Heat.class)
abstract class HeatMixin {
	@Shadow
	@Final
	@Mutable
	private static Kitchen.Heat[] $VALUES;

	@Invoker("<init>")
	private static Kitchen.Heat create(String name, int index) {
		throw new AssertionError();
	}

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void more(CallbackInfo info) {
		$VALUES = Arrays.copyOf($VALUES, 3);
		$VALUES[2] = create("FULL", 2);
	}

	/** The game compares with the one it has, so there must not be a second one. */
	@ModifyConstant(method = "<clinit>", constant = @Constant(stringValue = "LOW"))
	private static String renamed(String name) {
		return "COLD";
	}
}
