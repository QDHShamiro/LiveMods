package mod.a.mixin;

import java.util.List;

import com.llamalad7.mixinextras.sugar.Local;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import mini.game.Body;
import mini.game.Game;
import mini.game.Item;

@Mixin(Game.class)
abstract class RedirectMixin extends Body {
	private static final String MIX = "Lmini/game/Game;mix(Ljava/lang/String;JZ)Ljava/lang/String;";
	private static final String HEALTH = "Lmini/game/Game;health:I";
	private static final String SLOTS = "Lmini/game/Game;slots:[I";

	@Redirect(method = "redirectedCall", at = @At(value = "INVOKE", target = MIX))
	private String call(Game game, String a, long b, boolean c) {
		return "redirected";
	}

	@Redirect(method = "redirectedLocal", at = @At(value = "INVOKE", target = MIX))
	private String callWithLocal(Game game, String a, long b, boolean c, @Local(argsOnly = true) long level) {
		return a + level;
	}

	@Redirect(method = "redirectedStatic", at = @At(value = "INVOKE", target = "Lmini/game/Game;join(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"))
	private String callStatic(String a, String b) {
		return "redirected";
	}

	@Redirect(method = "redirectedSuper", at = @At(value = "INVOKE", target = "Lmini/game/Body;describe()Ljava/lang/String;"))
	private String callSuper(Body body) {
		return "redirected";
	}

	@Redirect(method = "redirectedGet", at = @At(value = "FIELD", target = HEALTH, opcode = Opcodes.GETFIELD))
	private int get(Game game) {
		return -1;
	}

	@Redirect(method = "redirectedPut", at = @At(value = "FIELD", target = HEALTH, opcode = Opcodes.PUTFIELD))
	private void put(Game game, int value) {
		game.health = -value;
	}

	@Redirect(method = "redirectedStaticGet", at = @At(value = "FIELD", target = "Lmini/game/Game;limit:I", opcode = Opcodes.GETSTATIC))
	private int getStatic() {
		return -1;
	}

	@Redirect(method = "redirectedArray", at = @At(value = "FIELD", target = SLOTS, args = "array=get"))
	private int getSlot(int[] slots, int index) {
		return -1;
	}

	@Redirect(method = "redirectedArraySet", at = @At(value = "FIELD", target = SLOTS, args = "array=set"))
	private void setSlot(int[] slots, int index, int value) {
		slots[index] = -value;
	}

	@Redirect(method = "redirectedLength", at = @At(value = "FIELD", target = SLOTS, args = "array=length"))
	private int length(int[] slots) {
		return -1;
	}

	@Redirect(method = "redirectedNew", at = @At(value = "NEW", target = "(Ljava/lang/String;)Lmini/game/Item;"))
	private Item create(String name) {
		return new Item("redirected");
	}

	@Redirect(method = "redirectedInstanceof", at = @At(value = "CONSTANT", args = "classValue=mini/game/Item"))
	private boolean check(Object value, Class<?> type) {
		return false;
	}

	@Redirect(method = "redirectedTwice", at = @At(value = "INVOKE", target = "Lmini/game/Game;()I"))
	private int both(Game game) {
		return 9;
	}

	@Redirect(method = "measure", at = @At(value = "INVOKE", target = "Ljava/lang/String;length()I"))
	private int sameName(String text) {
		return 100;
	}

	@Redirect(method = "measure", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I"))
	private int sameName(List<String> texts) {
		return 200;
	}

	/** Meant for another version of the game, mods do that. */
	@Redirect(method = "measure", at = @At(value = "INVOKE", target = "Ljava/lang/String;isBlank()Z"), require = 0)
	private boolean neverUsed(String text) {
		return true;
	}

	@Redirect(method = "notInThisVersion", at = @At(value = "INVOKE", target = "Ljava/lang/String;isBlank()Z"), require = 0)
	private boolean neverApplied(String text) {
		return true;
	}

	@Redirect(method = "sharedCall", at = @At(value = "INVOKE", target = MIX))
	private String shared(Game game, String a, long b, boolean c) {
		return "redirected";
	}
}
