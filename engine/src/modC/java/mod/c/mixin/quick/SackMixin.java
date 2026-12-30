package mod.c.mixin.quick;

import java.util.AbstractCollection;
import java.util.List;
import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import mini.game.Sack;

/** Its own versions of what the class has from Java. */
@Mixin(Sack.class)
abstract class SackMixin extends AbstractCollection<String> {
	@Shadow
	@Final
	private List<String> things;

	@Override
	public String toString() {
		return "sack of " + things.size();
	}

	@Override
	public boolean removeIf(Predicate<? super String> filter) {
		return things.removeIf(filter) | things.add("quick");
	}
}
