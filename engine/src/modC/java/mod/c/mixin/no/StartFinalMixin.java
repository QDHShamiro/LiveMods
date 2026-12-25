package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Menu;

@Mixin(Menu.class)
abstract class StartFinalMixin {
	@Shadow
	@Final
	@Mutable
	private static String FIRST;

	@Inject(method = "<clinit>", at = @At("RETURN"))
	private static void start(CallbackInfo info) {
		FIRST = "nothing";
	}
}
