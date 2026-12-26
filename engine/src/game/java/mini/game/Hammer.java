package mini.game;

public class Hammer extends Tool {
	@Override
	public String label() {
		return "hammer";
	}

	@Override
	public String shape() {
		return "T";
	}

	public String swing() {
		return "swing";
	}
}
