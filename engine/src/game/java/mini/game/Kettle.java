package mini.game;

import java.util.List;

/** Forgets who has made it. */
public class Kettle extends Pot {
	private String color;
	private int cups;

	public Kettle(List<String> makers, String color, int size) {
		super(size);
		this.color = color;
		cups = makers.size();
	}

	public int pour() {
		return ++cups;
	}

	public void paint(String color) {
		this.color = color;
	}

	public void repair(List<String> by) {
	}

	public String describe() {
		return color + " kettle";
	}
}
