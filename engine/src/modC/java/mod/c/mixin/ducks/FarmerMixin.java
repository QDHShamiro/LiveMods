package mod.c.mixin.ducks;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Farmer;
import mini.game.Moss;
import mod.c.Twin;

/** Asks the added method from outside, the way another part of the mod would. */
@Mixin(Farmer.class)
abstract class FarmerMixin {
	@ModifyReturnValue(method = "look", at = @At("RETURN"))
	private String looked(String text, Object thing) {
		if (!(thing instanceof Moss moss)) return text;
		Moss twin = (Moss) ((Twin) thing).twin();
		return text + " " + ((Twin) thing).colour() + " " + ((Twin) (Object) twin).colour() + " " + twin.height + " " + (twin != moss);
	}
}
