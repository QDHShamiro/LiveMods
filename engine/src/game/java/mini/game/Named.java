package mini.game;

public interface Named {
	default String label() {
		return "none";
	}
}
