package mini.game;

/** The world has only one of these for hours. */
public class Tourist extends Guest {
	public Tourist() {
		super(7);
	}

	public String tell() {
		return "tourist";
	}
}
