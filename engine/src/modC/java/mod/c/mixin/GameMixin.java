package mod.c.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Game;

/** Two other mods are in here since the start. */
@Mixin(value = Game.class, priority = 2000)
abstract class GameMixin {
	@Unique
	private int calls;

	@ModifyReturnValue(method = "armor", at = @At("RETURN"))
	private int moreArmor(int armor) {
		return armor + 100 * ++calls;
	}
}
