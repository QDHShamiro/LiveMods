package mod.d.mixin.fit;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

import mini.game.Porch;

/** One of the two has to find its place, but other mods have changed it since. */
@Mixin(Porch.class)
abstract class PorchMixin {
	@Group(name = "fit", min = 1, max = 1)
	@Redirect(method = "called", require = 0, at = @At(value = "INVOKE", target = "Lmini/game/Porch;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"))
	private String here(String a, String b) {
		return b + " fits";
	}

	@Group(name = "fit", min = 1, max = 1)
	@Redirect(method = "called", require = 0, at = @At(value = "INVOKE", target = "Lmini/game/Porch;otherVersion(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"))
	private String there(String a, String b) {
		return "never";
	}
}
