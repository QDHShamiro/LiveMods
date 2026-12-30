package mod.t.mixin;

import java.util.List;

import mini.game.Buffet;
import mod.t.ModT;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Buffet.class)
abstract class BuffetMixin {
	@Shadow
	@Final
	public static List<String> DISHES;

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void addDishes(CallbackInfo info) {
		DISHES.addAll(ModT.DISHES);
	}
}
