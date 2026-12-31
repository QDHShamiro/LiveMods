package mod.c.mixin.lack;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import mini.game.Heated;
import mini.game.Kettle;

/** Keeps what only the constructor gets. The interface makes the mod join in two tries. */
@Mixin(Kettle.class)
abstract class KettleMixin implements Heated {
	@Unique
	private List<String> makers;
	@Unique
	private String label;
	@Unique
	private String tint;
	@Unique
	private int poured;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void made(List<String> makers, String color, int size, CallbackInfo info) {
		this.makers = makers;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void labelled(List<String> makers, String color, int size, CallbackInfo info) {
		label = color + ' ' + size;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void tinted(CallbackInfo info, @Local(argsOnly = true) String color) {
		tint = color;
	}

	@Inject(method = "repair", at = @At("HEAD"))
	private void repaired(List<String> by, CallbackInfo info) {
		makers = by;
	}

	@Inject(method = "pour", at = @At("HEAD"), cancellable = true)
	private void poured(CallbackInfoReturnable<Integer> info) {
		poured++;
		if (firstMaker().isEmpty()) info.setReturnValue(0);
	}

	@Unique
	private String firstMaker() {
		return makers.get(0).trim();
	}

	@ModifyReturnValue(method = "describe", at = @At("RETURN"))
	private String byMaker(String text) {
		return text + " by " + firstMaker();
	}

	@ModifyReturnValue(method = "describe", at = @At("RETURN"))
	private String withLabel(String text) {
		return text + ", " + label + ' ' + tint + ", " + poured + (makers == null ? ", old" : "");
	}
}
