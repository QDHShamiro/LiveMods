package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Menu;

@Mixin(Menu.class)
abstract class StartFirstMixin {
	@Inject(method = "<clinit>", at = @At("HEAD"))
	private static void start(CallbackInfo info) {
	}
}
