package mod.f;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ModInitializer;

/** A library that comes inside another mod. */
public class Shelf implements ModInitializer {
	public static final List<String> THINGS = new ArrayList<>();

	@Override
	public void onInitialize() {
		THINGS.add("shelf");
	}
}
