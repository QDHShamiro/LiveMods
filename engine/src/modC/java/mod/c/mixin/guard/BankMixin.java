package mod.c.mixin.guard;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import mini.game.Bank;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Bank.class)
abstract class BankMixin {
	@ModifyReturnValue(method = "open", at = @At("RETURN"))
	private String guarded(String state) {
		return state + ", guarded";
	}
}
