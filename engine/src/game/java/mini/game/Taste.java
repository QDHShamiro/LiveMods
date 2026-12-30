package mini.game;

public enum Taste {
	SWEET(3), SOUR(1);

	private final int sugar;

	Taste(int sugar) {
		this.sugar = sugar;
	}

	public int sugar() {
		return sugar;
	}

	public static String tell(Taste taste) {
		return switch (taste) {
			case SWEET -> "like candy";
			case SOUR -> "like a lemon";
			default -> "like something else";
		};
	}
}
