package mod.open;

import mini.game.Safe;

public class BigSafe extends Safe {
	public BigSafe() {
		super(9);
	}

	@Override
	public int weight() {
		return 500;
	}

	@Override
	protected String method_7() {
		return "two locks";
	}
}
