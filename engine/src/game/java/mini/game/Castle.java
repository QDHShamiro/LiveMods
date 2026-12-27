package mini.game;

import java.util.ArrayList;
import java.util.List;

/** The game creates it once, and it creates its tower itself. */
public class Castle {
	public static final List<String> LOG = new ArrayList<>();
	public final Tower tower;

	public Castle() {
		LOG.add("walls");
		tower = new Tower();
		raise("flag", 3);
	}

	private void raise(String flag, int height) {
		LOG.add(flag);
	}
}
