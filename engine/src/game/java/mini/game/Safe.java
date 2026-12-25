package mini.game;

/** Nobody can build on it. */
public final class Safe {
	public Vault vault() {
		return new Vault();
	}

	public Named door() {
		return new Vault();
	}
}
