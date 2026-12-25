package mod.c;

public interface Marked {
	default String mark() {
		return "marked " + wrap(markName());
	}

	default String markName() {
		return "default";
	}

	private String wrap(String text) {
		return "(" + text + ")";
	}
}
