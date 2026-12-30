package mini.game;

/** Java gives a child with a version of its own a second method that returns an Object. */
public abstract class Shelf<T> {
	private final T first;

	protected Shelf(T first) {
		this.first = first;
	}

	public T top() {
		return first;
	}
}
