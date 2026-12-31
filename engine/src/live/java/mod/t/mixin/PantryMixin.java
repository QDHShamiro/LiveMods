package mod.t.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Pantry;
import mod.t.ModT;

/** Brings a field whose value the mod only knows after its start. */
@Mixin(Pantry.class)
abstract class PantryMixin {
	@Unique
	private static final String SEAL = ModT.seal.trim();

	@Inject(method = "seal", at = @At("RETURN"), cancellable = true)
	private static void ofMod(CallbackInfoReturnable<String> info) {
		info.setReturnValue(SEAL);
	}
}
