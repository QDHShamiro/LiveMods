package mod.c.mixin.fit;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.BookShelf;
import mini.game.Shelf;

@Mixin(BookShelf.class)
abstract class BookShelfMixin extends Shelf<String> {
	private BookShelfMixin() {
		super("");
	}

	@Override
	public String top() {
		return super.top() + " c";
	}
}
