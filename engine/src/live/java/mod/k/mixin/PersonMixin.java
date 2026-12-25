package mod.k.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The test replaces the target with some of the crowd. */
@Mixin(targets = "mini.crowd.Nobody", remap = false)
abstract class PersonMixin {
	@ModifyReturnValue(method = "name", at = @At("RETURN"))
	private String greet(String name) {
		return name + "!";
	}
}
