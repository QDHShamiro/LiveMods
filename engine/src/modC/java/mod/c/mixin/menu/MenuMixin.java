package mod.c.mixin.menu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Menu;

@Mixin(Menu.class)
abstract class MenuMixin {
	@Unique
	private static final String DISH = "cake".trim();
	@Shadow
	private static int limit;

	@Shadow
	private static String add(String dish) {
		throw new AssertionError();
	}

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void start(CallbackInfo info) {
		add(DISH);
		limit++;
	}

	@Inject(method = "limit", at = @At("HEAD"), cancellable = true)
	private static void limit(CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(limit * 100);
	}
}
