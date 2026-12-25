package team.creative.creativecore;

import java.util.ArrayList;
import java.util.List;

/** Where CreativeCore keeps the callbacks it runs itself. */
public final class CreativeCore {
	public static final Loader LOADER = new Loader();

	private CreativeCore() {
	}

	public static final class Loader {
		public final List<Runnable> RENDER_START = new ArrayList<>();
	}
}
