package mod.c.mixin.fill;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mini.game.Plant;

/** Fills its fields at the end of the constructors, like most mods that keep something for every entity or chunk. */
@Mixin(Plant.class)
abstract class PlantMixin {
	@Unique
	private static int pots;

	@Shadow
	@Final
	private String name;

	@Unique private int drops = 1;
	@Unique
	private String pot;
	@Unique
	private String label;
	@Unique
	private String seeds;
	@Unique
	private String soil;

	@Inject(method = "<init>*", at = @At("RETURN"))
	private void potted(CallbackInfo info) {
		fillPot();
	}

	@Unique
	private void fillPot() {
		pot = "pot " + ++pots;
	}

	@Inject(method = "<init>*", at = @At("TAIL"))
	private void labelled(CallbackInfo info) {
		label = name.substring(4);
	}

	@Inject(method = "<init>(I)V", at = @At("RETURN"))
	private void sown(CallbackInfo info) {
		seeds = "sown";
	}

	@Inject(method = "<init>(Ljava/lang/String;)V", at = @At("RETURN"))
	private void namedInSoil(String name, CallbackInfo info) {
		fillSoil();
	}

	@Inject(method = "<init>(I)V", at = @At("RETURN"))
	private void sownInSoil(int seeds, CallbackInfo info) {
		fillSoil();
	}

	@Inject(method = "<init>()V", at = @At("RETURN"))
	private void growsInSoil(CallbackInfo info) {
		fillSoil();
	}

	@Unique
	private void fillSoil() {
		soil = "soil";
	}

	@ModifyReturnValue(method = "ground", at = @At("RETURN"))
	private String grounded(String text) {
		return soil;
	}

	@Inject(method = "water", at = @At("HEAD"))
	private void watered(CallbackInfo info) {
		drops++;
	}

	@ModifyReturnValue(method = "describe", at = @At("RETURN"))
	private String described(String text) {
		return String.join(", ", text, String.valueOf(drops), pot, label, seeds);
	}
}
