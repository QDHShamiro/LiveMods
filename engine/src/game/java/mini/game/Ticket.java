package mini.game;

import java.util.List;

/** Some records of the real game have marks that Java forgets as soon as it has loaded them. */
public record Ticket(@Mark String name, int seat, @Mark List<String> extras) {
	private @interface Mark {
	}
}
