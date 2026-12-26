package mini.game;

import java.util.ArrayList;
import java.util.List;

/** Guests come and go, but one can be there for hours. */
public class Guest {
	public final List<String> log = new ArrayList<>();

	public Guest(int nights) {
		log.add(nights + " nights");
	}
}
