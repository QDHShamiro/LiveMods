package mod.p;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ModInitializer;

/** A library that closes its list when all mods have started. This time it joins itself. */
public class ModP implements ModInitializer {
	public static final List<String> STEPS = new ArrayList<>();

	public static final class Names {
		static final Names INSTANCE = new Names();
		private boolean closed;

		private Names() {
			STEPS.add("names");
		}

		public void close() {
			closed = true;
		}
	}

	@Override
	public void onInitialize() {
		STEPS.add("library");
		Names.INSTANCE.close();
	}
}
