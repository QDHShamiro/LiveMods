package mod.c.mixin.open;

import java.util.List;

import mini.game.Room;
import mini.game.Stage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Stage.class)
abstract class StageMixin {
	@Shadow
	@Final
	public List<String> log;
	@Shadow
	public Room room;

	@Inject(method = "light", at = @At("TAIL"))
	private void lit(Room next, CallbackInfo info) {
		log.add("lit " + (room == next));
	}

	@Inject(method = "open", at = @At("TAIL"))
	private void opened(CallbackInfo info) {
		log.add("opened");
	}

	@Inject(method = "prepare", at = @At("TAIL"))
	private void ready(Room next, CallbackInfo info) {
		log.add("ready " + (next != null) + " " + (room == null));
	}

	@Inject(method = "open", at = @At("HEAD"))
	private void asked(CallbackInfo info) {
		log.add("asked " + (room == null));
	}

	@Inject(method = "build", at = @At("RETURN"))
	private void built(CallbackInfo info) {
		log.add("built");
	}

	@Inject(method = "build", at = @At("HEAD"))
	private void planned(CallbackInfo info) {
		log.add("planned");
	}

	/** Decides something about the opening, and that is over. */
	@Inject(method = "open", at = @At("HEAD"), cancellable = true)
	private void allowed(Room next, CallbackInfo info) {
		log.add("allowed");
		if (next == null) info.cancel();
	}
}
