package mod.k.mixin;

import mini.game.Person;
import mini.game.Porch;

import org.spongepowered.asm.mixin.Mixin;

/** The test lets {@code meet} make many of the crowd, so Java has to load all of them to check this one method. */
@Mixin(value = Porch.class, remap = false)
abstract class PorchMixin {
	private Person meet(int number) {
		return null;
	}
}
