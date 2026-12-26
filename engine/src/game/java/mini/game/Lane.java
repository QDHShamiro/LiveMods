package mini.game;

public interface Lane extends Road {
	@Override
	default String name() {
		return "lane";
	}
}
