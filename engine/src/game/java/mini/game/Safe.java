package mini.game;

/** Nobody can build on it. */
public final class Safe {
	private final int size;

	public Safe() {
		this(1);
	}

	Safe(int size) {
		this.size = size;
	}

	public int size() {
		return size;
	}

	public final int weight() {
		return size * 10;
	}

	/** Named like the methods of the game before 26.1. */
	private String method_7() {
		return "one lock";
	}

	private String method_8() {
		String color = "gray";
		return "a " + color + " door";
	}

	public String look() {
		return method_8();
	}

	public String locks() {
		return method_7() + ", " + weight() + " kg";
	}

	public Vault vault() {
		return new Vault();
	}

	public Named door() {
		return new Vault();
	}
}
