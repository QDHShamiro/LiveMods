package mini.game;

/** There are many of these, and some are older than the mods that join later. */
public class Plant {
	private final String name;

	public Plant(String name) {
		this.name = name;
		water();
	}

	public Plant(int seeds) {
		name = seeds + " seeds";
	}

	public Plant() {
		this("grass");
	}

	public void water() {
	}

	public String ground() {
		return "none";
	}

	public String describe() {
		return name;
	}
}
