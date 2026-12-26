package mod.c.mixin.road;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import mini.game.Road;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Road.class)
interface RoadMixin {
	@ModifyReturnValue(method = "sign", at = @At("RETURN"))
	default String signed(String text) {
		return text + ", " + modC$width();
	}

	@Unique
	default String modC$width() {
		return "wide";
	}
}
