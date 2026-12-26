package mini.game;

import java.util.function.UnaryOperator;

/** Many methods have the same name. A mod that says nothing but the name means the first one. */
public class Bell implements UnaryOperator<String> {
	@Override
	public String apply(String name) {
		return "ding " + name;
	}

	public String apply(int times) {
		return "ding " + times;
	}

	public String apply(long times) {
		return "ding ding " + times;
	}

	public String apply(char tone) {
		return "dong " + tone;
	}

	public String apply(double strength) {
		return "dong dong " + strength;
	}

	public String apply(boolean loud) {
		return loud ? "DING" : "ding";
	}

	public String apply(String name, int times) {
		return apply(name) + ' ' + apply(times);
	}
}
