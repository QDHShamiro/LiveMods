package mod.d.mixin.fit;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.BookShelf;
import mini.game.Shelf;

@Mixin(value = BookShelf.class, priority = 2000)
abstract class BookShelfMixin extends Shelf<String> {
	private BookShelfMixin() {
		super("");
	}

	@Override
	public String top() {
		return super.top() + " d";
	}
}
