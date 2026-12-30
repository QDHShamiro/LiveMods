package mod.t.mixin;

import mini.game.Depot;
import mini.game.Rack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Rack.class)
abstract class RackMixin {
	@Inject(method = "fill", at = @At("TAIL"))
	private static void more(CallbackInfo info) {
		Depot.TOOLS.add("drill");
	}
}
