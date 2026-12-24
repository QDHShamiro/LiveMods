package mini.game;

public class Item extends Body {
	private final String name;

	public Item(String name) {
		this.name = name;
	}

	@Override
	public String describe() {
		return name;
	}
}
