package dev.qdhshamiro.livemods.part;

import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
//? if >=1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.20
import net.minecraft.world.item.CreativeModeTabs;

import dev.qdhshamiro.livemods.engine.load.LiveLoader;
//? if >=1.20
import dev.qdhshamiro.livemods.mixin.CreativeTabsAccess;

/** The game takes blocks, items and the like only while it starts. For mods that join later its lists open once more. */
public final class LateRegistries {
	private static final Set<Closable> OPEN = new LinkedHashSet<>();

	/** Such a list. */
	public interface Closable {
		boolean livemods$isOpen();

		void livemods$close();

		boolean livemods$has(Object value);

		void livemods$replace(Object old, Object next);
	}

	private LateRegistries() {
	}

	/** @return whether a mod that joins right now may write to the list */
	public static boolean open(Closable registry) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || !LiveLoader.isStarting() || !client.isSameThread()) return false;
		if (OPEN.isEmpty()) LiveLoader.afterStart(LateRegistries::close);
		OPEN.add(registry);
		return true;
	}

	/** A mod has changed how the game makes one of its values. The lists know that by its name, and worlds are saved with it. */
	public static void replace(Object old, Object next) {
		for (Object each : all()) {
			if (!(each instanceof Closable registry) || !registry.livemods$has(old)) continue;
			HeldWorld.hold(Minecraft.getInstance(), HeldWorld.LONGEST); // it reads the same lists
			try {
				registry.livemods$replace(old, next);
			} finally {
				HeldWorld.letGo();
			}
		}
	}

	private static void close() {
		try {
			// a mod may have brought its own list
			for (Object each : all()) {
				if (each instanceof Closable registry && registry.livemods$isOpen()) OPEN.add(registry);
			}
			OPEN.forEach(Closable::livemods$close);
			//? if >=26.1
			//giveComponents(Minecraft.getInstance());
			//? if >=1.20 {
			CreativeModeTabs.validate();
			CreativeTabsAccess.livemods$forget(null);
			//?}
		} finally {
			OPEN.clear();
		}
	}

	static Iterable<? extends Registry<?>> all() {
		//? if >=1.19.3
		return BuiltInRegistries.REGISTRY;
		//? else
		//return Registry.REGISTRY;
	}
	//? if >=26.1 {

	/*// what an item is made of is only known since the world was loaded
	private static void giveComponents(Minecraft client) {
		if (client.level == null) return;
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(client.level.registryAccess()).forEach(each -> each.apply());
	}
	*///?}
}
