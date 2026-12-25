package mod.a.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import mini.game.Body;
import mini.game.Game;
import mini.game.Named;

@Mixin(Game.class)
abstract class OverwriteMixin extends Body implements Named {
	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public String title() {
		return "overwritten";
	}

	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public static int sum(int a, long b) {
		return -1;
	}

	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public String busy() {
		return "overwritten busy";
	}

	/**
	 * @author test
	 * @reason test
	 */
	@Overwrite
	public String wrappedOverwrite() {
		return "overwritten";
	}

	@Override
	public int weight() {
		return super.weight() + 100;
	}

	@Override
	public String label() {
		return "labelled";
	}
}
