package mod.m;

import java.util.ArrayList;
import java.util.List;

import mod.l.Guest;
import net.fabricmc.api.ModInitializer;

/** Lets a library start it. */
public class ModM implements ModInitializer, Guest {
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
