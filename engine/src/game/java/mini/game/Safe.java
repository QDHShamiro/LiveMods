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

	public Vault vault() {
		return new Vault();
	}

	public Named door() {
		return new Vault();
	}
}
