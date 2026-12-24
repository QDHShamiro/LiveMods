package mini.game;

import java.util.List;

@FunctionalInterface
public interface Listener {
	void hear(List<String> log);
}
