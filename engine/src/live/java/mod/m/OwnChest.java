package mod.m;

/** Builds on the version of its own mod. */
public class OwnChest extends GoldChest {
	@Override
	public String lid() {
		return "my " + super.lid();
	}
}
