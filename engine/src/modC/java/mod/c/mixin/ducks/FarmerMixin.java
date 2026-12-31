package mod.c.mixin.ducks;

import java.lang.invoke.MethodHandles;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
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
		return text + " " + ((Twin) thing).colour() + " " + held(twin).colour() + " " + twin.height + " " + (twin != moss)
				+ " " + Twin.class.isAssignableFrom(Moss.class) + " " + Twin.class.isAssignableFrom(Farmer.class)
				+ " " + Twin.class.cast(thing).colour() + " " + Twin.class.isInstance(thing) + " " + Twin.class.isInstance(this) + " " + Twin.class.cast(null);
	}

	/** A handle casts what it returns by itself. */
	@Unique
	private static Twin held(Moss moss) {
		try {
			return (Twin) MethodHandles.identity(Moss.class).invoke(moss);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}
}
