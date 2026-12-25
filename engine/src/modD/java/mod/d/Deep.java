package mod.d;

public interface Deep {
	int modD$depth();

	default String modD$name() {
		return "deep";
	}
}
