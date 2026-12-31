package mini.game;

import java.util.List;

/** Keeps what it gets. */
public final class SpiceFinder implements Finder<Spice> {
	private final List<Spice> spices;

	SpiceFinder(Spice... spices) {
		this.spices = List.of(spices);
	}

	@Override
	public Spice find(String name) {
		return spices.stream().filter(spice -> spice.name().equals(name)).findFirst().orElse(null);
	}
}
