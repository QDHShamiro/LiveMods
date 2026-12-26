package mod.rust.mixin;

import mini.game.Attic;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Another mod has made this method public, but it was private when Mixin has read it. */
@Mixin(Attic.class)
abstract class AtticMixin {
	@ModifyVariable(method = "dust", at = @At("HEAD"), ordinal = 0)
	private int more(int layers) {
		return layers + 1;
	}
}
