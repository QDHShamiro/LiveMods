package mod.t;

/** Gets into the game through the interface that builds on it. */
public interface Coloured {
	default String colour() {
		return "gold";
	}
}
