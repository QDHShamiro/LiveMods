package mini.game;

import java.util.ArrayList;
import java.util.List;

/** The game creates it once and keeps it. */
public class Lobby {
	public final List<String> log = new ArrayList<>();
	public final Desk desk;
	public int chairs = 4;

	public Lobby(String name, Desk desk, int size) {
		this.desk = desk;
		log.add(name.trim() + size);
	}
}
