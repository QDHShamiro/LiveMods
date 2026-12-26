package mini.game;

/** Everything it can do is in the interface itself. */
public interface Road {
	String name();

	default String sign() {
		return name() + " " + 1;
	}
}
