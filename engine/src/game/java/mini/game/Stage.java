package mini.game;

import java.util.ArrayList;
import java.util.List;

/** Shows one room for a long time, like the game shows a world. */
public class Stage {
	public final List<String> log = new ArrayList<>();
	public Room room;

	public void open(Room next) {
		prepare(next);
		room = next;
		light(next);
	}

	/** Like a world that the server loads. */
	public void build() {
		log.add("builds");
	}

	private void prepare(Room next) {
		log.add("prepares");
	}

	private void light(Room next) {
		log.add("lights");
	}
}
