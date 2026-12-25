package mini.game;

import java.util.ArrayList;
import java.util.List;

/** Only exists once, in the lobby. */
public class Desk {
	public final List<String> log = new ArrayList<>();
	public int drawers;

	public Desk(String wood) {
		log.add(wood);
		drawers = wood.length();
	}
}
