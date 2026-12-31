package dev.qdhshamiro.livemods.part;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
//? if >=26.1
//import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Registry;
//? if >=26.1 {
/*import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySynchronization;
*///?}
//? if >=1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.20
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.state.BlockState;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.load.LiveLoader;
//? if >=1.20
import dev.qdhshamiro.livemods.mixin.CreativeTabsAccess;

/** The game takes blocks, items and the like only while it starts. For mods that join later its lists open once more. */
public final class LateRegistries {
	private static final Logger LOG = LogUtils.getLogger();
	private static final Set<Closable> OPEN = new LinkedHashSet<>();
	private static final Set<BlockState> WAITING = new LinkedHashSet<>();
	private static boolean isAsking;
	private static boolean hasNew;

	/** Such a list. */
	public interface Closable {
		boolean livemods$isOpen();

		void livemods$close();

		boolean livemods$has(Object value);

		void livemods$replace(Object old, Object next);
	}

	private LateRegistries() {
	}

	/** @return whether mods write to the list right now, although the game has closed it long ago */
	public static boolean isOpenAgain(Closable registry) {
		return OPEN.contains(registry);
	}

	/** @return whether a mod that joins right now may write to the list */
	public static boolean open(Closable registry) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || !LiveLoader.isStarting() || !client.isSameThread()) return false;
		if (OPEN.isEmpty()) LiveLoader.afterStart(LateRegistries::close);
		OPEN.add(registry);
		return true;
	}

	/**
	 * The game asks a new block for its shape as soon as it is in the list. At the start, mods can add blocks before that
	 * begins, so the shape of one can need others that are not there yet. For mods that join later all of them wait.
	 *
	 * @return whether the block gets asked later
	 */
	public static boolean waits(BlockState state) {
		Minecraft client = Minecraft.getInstance();
		if (isAsking || !LiveLoader.isStarting() || client != null && !client.isSameThread()) return false;
		if (WAITING.isEmpty()) LiveLoader.afterStart(LateRegistries::askBlocks);
		WAITING.add(state);
		return true;
	}

	private static void askBlocks() {
		List<BlockState> states = List.copyOf(WAITING);
		WAITING.clear();
		isAsking = true;
		try {
			states.forEach(LateRegistries::ask);
		} finally {
			isAsking = false;
		}
	}

	/** Hooks of other mods can look at who touches the block. That player has a world with tags, a new thing in it has none yet. */
	private static void ask(BlockState state) {
		try {
			state.initCache();
		} catch (IllegalStateException e) {
			LOG.info("{} gets its shape later: {}", state, e.toString());
			MissedStart.tryLater(state::initCache);
		}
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
			hasNew = true;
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

	/** @return whether anything was added since the last time this was asked */
	static boolean hadNew() {
		boolean had = hasNew;
		hasNew = false;
		return had;
	}
	//? if >=26.1 {

	/*// What an item is made of can need the tags and the lists of data packs, so those come first.
	static void giveComponents(Minecraft client) {
		if (client.level == null) return;
		RegistryAccess player = client.level.registryAccess();
		IntegratedServer world = client.getSingleplayerServer();
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(world == null ? player : world.registryAccess()).forEach(each -> each.apply());
		if (world == null) return;
		// the player has a copy of some lists
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(player).forEach(each -> {
			if (RegistrySynchronization.isNetworkable(each.key())) each.apply();
		});
	}
	*///?}
}
