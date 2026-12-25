package mod.c.mixin.once;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

import mini.game.Desk;
import mini.game.Lobby;

@Mixin(Lobby.class)
abstract class LobbyMixin {
	@Unique
	private int visitors = 7;
	@Shadow
	@Final
	public List<String> log;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void ready(String name, Desk desk, int size, CallbackInfo info) {
		log.add("ready " + ++visitors + ' ' + desk.log);
	}

	@Inject(method = "<init>(Ljava/lang/String;Lmini/game/Desk;I)V", at = @At("TAIL"))
	private void fails(CallbackInfo info) {
		throw new IllegalStateException("broken " + info.getId());
	}

	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/String;trim()Ljava/lang/String;"))
	private String named(String name) {
		log.add("named " + name);
		return name;
	}

	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/lang/String;trim()Ljava/lang/String;"))
	private String over(String name) {
		log.add("over");
		return name;
	}
}
