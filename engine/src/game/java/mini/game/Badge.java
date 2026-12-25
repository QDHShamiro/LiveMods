package mini.game;

import java.util.function.Consumer;

/** Tells about itself while it is still being made, like a key of the real game. */
public class Badge {
	public Badge(Consumer<Badge> list) {
		this("nobody", list);
	}

	public Badge(String name, Consumer<Badge> list) {
		list.accept(this);
	}
}
