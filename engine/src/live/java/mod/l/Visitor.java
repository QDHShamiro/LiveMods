package mod.l;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ModInitializer;

/** Lets the library start it. */
public class Visitor implements ModInitializer, Guest {
	public static final List<String> STEPS = new ArrayList<>();

	@Override
	public void arrive() {
		STEPS.add("arrived");
	}

	@Override
	public void onInitialize() {
		STEPS.add("started");
	}
}
