package mod.c.mixin.bank;

import mini.game.Bank;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Bank.class)
public interface BankAccess {
	@Invoker
	static int callDoubled(int coins) {
		throw new AssertionError();
	}
}
