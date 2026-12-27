package mini.game;

import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** A list of its own, with everything else from Java. */
public class Sack extends AbstractCollection<String> {
	private final List<String> things = new ArrayList<>();

	public Sack(String... things) {
		this.things.addAll(List.of(things));
	}

	@Override
	public Iterator<String> iterator() {
		return things.iterator();
	}

	@Override
	public int size() {
		return things.size();
	}

	/** @return what is written on it */
	public String label() {
		return toString();
	}

	public boolean drop(String thing) {
		return removeIf(thing::equals);
	}
}
