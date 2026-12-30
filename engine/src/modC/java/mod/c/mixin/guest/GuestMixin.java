package mod.c.mixin.guest;

import java.util.List;

import mini.game.Guest;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Guest.class)
abstract class GuestMixin {
	@Shadow
	@Final
	public List<String> log;

	@Unique
	protected String mood;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void greeted(CallbackInfo info) {
		log.add("greeted");
	}

	/** Nobody knows any more what an old guest has said. */
	@Inject(method = "<init>", at = @At("TAIL"))
	private void counted(int nights, CallbackInfo info) {
		log.add("pays " + nights * 5);
	}
}
