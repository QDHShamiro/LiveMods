package mod.c.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import mini.game.Body;
import mini.game.Room;
import mod.c.Counting;

@Mixin(Room.class)
abstract class RoomMixin extends Body implements Counting {
	@Unique
	private static final List<String> HISTORY = new ArrayList<>(List.of("start"));
	@Unique
	private static int rooms = 7;

	@Unique
	private static String twice(String word) {
		return word + word;
	}

	@Shadow
	@Final
	private List<String> things;
	@Shadow
	private int size;
	@Shadow
	protected String owner;

	// On one line each: Mixin tells the start values from the constructor by the line numbers and would lose the first.
	@Unique private int count = 5;
	@Unique private final List<String> notes = new ArrayList<>(List.of("fresh"));
	@Unique
	private double untouched;
	@Unique
	private boolean busy;
	@Unique
	private Counting twin;
	@Unique
	private Counting[] twins;

	@Shadow
	private String clean(String thing) {
		throw new AssertionError();
	}

	@Shadow
	protected abstract int secret(int factor);

	@Inject(method = "<init>(I)V", at = @At("RETURN"))
	private void created(int size, CallbackInfo info) {
		notes.add("made with " + size);
		HISTORY.add("room " + ++rooms);
	}

	@Override
	public int modC$count() {
		return count;
	}

	@Override
	public void modC$setCount(int count) {
		this.count = count;
	}

	@Override
	public List<String> modC$notes() {
		return notes;
	}

	@Override
	public Counting modC$self() {
		twin = this;
		twins = new Counting[] {twin};
		return twins[0];
	}

	@Inject(method = "put", at = @At("HEAD"), cancellable = true)
	private void counted(String thing, CallbackInfo info) {
		count++;
		untouched += 0.5;
		if (thing.equals("nothing")) info.cancel();
	}

	@Inject(method = "sorted", at = @At("RETURN"), cancellable = true)
	private void more(CallbackInfoReturnable<List<String>> info) {
		List<String> all = new ArrayList<>(info.getReturnValue());
		all.add(clean(" added "));
		all.addAll(things.stream().map(this::decorate).toList());
		info.setReturnValue(all);
	}

	@Unique
	private String decorate(String thing) {
		return thing + "*" + size;
	}

	@Unique
	private String parent() {
		return super.describe();
	}

	@ModifyReturnValue(method = "describe", at = @At("RETURN"))
	private String described(String text) {
		Supplier<String> name = this::markName;
		return text + " of " + parent() + ", " + name.get() + ", " + HISTORY.get(0);
	}

	@ModifyVariable(method = "open", at = @At("HEAD"), argsOnly = true)
	private String key(String key) {
		return key + secret(1);
	}

	@Redirect(method = "windows", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"))
	private int allWindows(int wanted, int limit) {
		return wanted + limit;
	}

	@WrapOperation(method = "open", at = @At(value = "INVOKE", target = "Lmini/game/Room;secret(I)I"))
	private int knows(Room room, int length, Operation<Integer> original, @Local(argsOnly = true) String key) {
		return key.startsWith("master") ? 100 : original.call(room, length);
	}

	@WrapMethod(method = "price")
	private long discount(int days, Operation<Long> original) {
		return original.call(days) - count;
	}

	@ModifyConstant(method = "height", constant = @Constant(doubleValue = 2.5))
	private double higher(double height) {
		return height * 2;
	}

	@ModifyArgs(method = "windows", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"))
	private void fewer(Args args) {
		args.set(1, (int) args.get(1) - 1);
	}

	@ModifyArg(method = "sorted", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;map(Ljava/util/function/Function;)Ljava/util/stream/Stream;"))
	private java.util.function.Function<String, String> cleaner(java.util.function.Function<String, String> old) {
		return thing -> old.apply(thing) + owner.length();
	}

	@Inject(method = "doors", at = @At("HEAD"))
	private void before(CallbackInfoReturnable<Integer> info, @Share("doors") LocalIntRef doors) {
		doors.set(count);
	}

	@ModifyExpressionValue(method = "doors", at = @At(value = "CONSTANT", args = "intValue=1"))
	private int after(int old, @Share("doors") LocalIntRef doors) {
		return old + doors.get();
	}

	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public String sign() {
		return "way out " + rooms;
	}
}
