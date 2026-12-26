package mod.c.mixin.ducks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import mini.game.Growable;
import mini.game.Moss;
import mod.c.Twin;

@Mixin(Moss.class)
abstract class MossMixin implements Growable, Cloneable, Twin {
	@Unique
	private String colour = "green";

	@Override
	public boolean canGrow() {
		return false;
	}

	@Override
	public Object twin() {
		paint();
		return clone();
	}

	@Override
	public Object clone() {
		try {
			return super.clone();
		} catch (CloneNotSupportedException e) {
			throw new AssertionError(e);
		}
	}

	@Override
	public String colour() {
		return colour;
	}

	@Unique
	public void paint() {
		colour = "brown";
	}
}
