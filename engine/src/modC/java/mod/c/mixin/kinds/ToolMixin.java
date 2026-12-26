package mod.c.mixin.kinds;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Tool;

/** Adds a method without code, which the mixin of a child gives it, and one that every child has anyway. */
@Mixin(Tool.class)
abstract class ToolMixin {
	@Unique
	abstract String kind();

	public String shape() {
		return "none";
	}

	public String label() {
		return "tool";
	}

	@ModifyReturnValue(method = "use", at = @At("RETURN"))
	private String used(String text) {
		return text + " " + kind();
	}
}
