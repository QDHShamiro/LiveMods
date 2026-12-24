package mod.a.mixin;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import mini.game.Game;
import mini.game.Listener;
import mod.a.Tagged;

@Mixin(Game.class)
abstract class InjectorMixin implements Tagged {
	@Unique
	private String tag;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void prepare(CallbackInfo info) {
		remember("ready");
	}

	@Unique
	private void remember(String value) {
		tag = value;
	}

	@Override
	public String modATag() {
		return tag;
	}

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void stopTick(CallbackInfo info) {
		info.cancel();
	}

	@Inject(method = "damage", at = @At("RETURN"), cancellable = true)
	private void doubleDamage(int amount, CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(info.getReturnValue() * 2);
	}

	@ModifyArg(method = "greet", at = @At(value = "INVOKE", target = "Lmini/game/Game;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"), index = 1)
	private String shout(String first, String name) {
		return name.toUpperCase() + first.length();
	}

	@ModifyConstant(method = "isText", constant = @Constant(classValue = String.class))
	private boolean everythingIsText(Object thing, Class<?> wanted) {
		return true;
	}

	@ModifyArg(method = "whisper", at = @At(value = "INVOKE", target = "Lmini/game/Game;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"), index = 1)
	private String louder(String name, @Local(argsOnly = true) int volume) {
		return name + volume;
	}

	@ModifyArgs(method = "move", at = @At(value = "INVOKE", target = "Lmini/game/Game;at(IJ)Ljava/lang/String;"))
	private void shift(Args args) {
		args.set(0, (int) args.get(0) + 100);
		args.set(1, (long) args.get(1) + 100);
	}

	@ModifyConstant(method = "reach", constant = @Constant(doubleValue = 3.0))
	private double longArm(double reach) {
		return reach + 2;
	}

	@ModifyVariable(method = "speed", at = @At("HEAD"), argsOnly = true)
	private int faster(int input) {
		return input + 1;
	}

	@Inject(method = "listen", at = @At("HEAD"))
	private void listen(Consumer<Listener> event, CallbackInfo info) {
		event.accept(log -> log.add("mixin a"));
	}
}
