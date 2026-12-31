package mini.game;

/** Never changes after it was made. */
public interface Finder<T> {
	T find(String name);
}
