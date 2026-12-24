package mod.a.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import mini.game.Body;
import mini.game.Game;
import mini.game.Item;

@Mixin(Game.class)
abstract class ExtrasMixin {
	private static final String MIX = "Lmini/game/Game;mix(Ljava/lang/String;JZ)Ljava/lang/String;";

	@ModifyReturnValue(method = "armor", at = @At("RETURN"))
	private int moreArmor(int armor) {
		return armor + 10;
	}

	@ModifyExpressionValue(method = "level", at = @At(value = "INVOKE", target = "Lmini/game/Game;base()J"))
	private long higherBase(long base) {
		return base * 10;
	}

	@ModifyReceiver(method = "look", at = @At(value = "INVOKE", target = "Lmini/game/Body;describe()Ljava/lang/String;"))
	private Body lookElsewhere(Body body) {
		return new Item("swapped");
	}

	@WrapWithCondition(method = "chat", at = @At(value = "INVOKE", target = "Lmini/game/Game;write(Ljava/lang/String;)V"))
	private boolean mute(Game game, String message) {
		return false;
	}

	@WrapOperation(method = "wrappedCall", at = @At(value = "INVOKE", target = MIX))
	private String wrapCall(Game game, String a, long b, boolean c, Operation<String> original, @Local(argsOnly = true) String first) {
		return "<" + original.call(game, a, b + 1, !c) + first + ">";
	}

	@WrapOperation(method = "wrappedField", at = @At(value = "FIELD", target = "Lmini/game/Game;health:I"))
	private int wrapField(Game game, Operation<Integer> original) {
		return original.call(game) + 1000;
	}

	@WrapMethod(method = "wrappedMethod")
	private long wrapMethod(int a, long b, Operation<Long> original) {
		return -original.call(a, b);
	}

	@WrapMethod(method = "wrappedStatic")
	private static String wrapStatic(String text, Operation<String> original) {
		return "[" + original.call(text) + "]";
	}

	@WrapMethod(method = "wrappedVoid")
	private void wrapVoid(Operation<Void> original) {
	}
}
