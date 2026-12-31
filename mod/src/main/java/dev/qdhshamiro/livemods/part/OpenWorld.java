package dev.qdhshamiro.livemods.part;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.qdhshamiro.livemods.engine.boost.LateObjects;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import net.fabricmc.loader.api.FabricLoader;

/** What single mods and libraries need from a world before they hear that it starts. */
public final class OpenWorld {
	private static final Logger LOG = LoggerFactory.getLogger("livemods");
	/** The library has moved its classes. */
	private static final List<String> CONFIGS = List.of("net.neoforged.fml.config.ConfigTracker", "fuzs.forgeconfigapiport.fabric.fml.config.ConfigTracker");
	/** What the library calls the settings of a world, the second one since 26.x. */
	private static final Set<String> OF_A_WORLD = Set.of("SERVER", "SYNCED");
	private static final String LIBRARY = "forgeconfigapiport";
	/** The commands of a world as they were before the game has changed them into its own trees. Empty before 26.4. */
	public static final Map<Object, Object> COMMANDS = Collections.synchronizedMap(new WeakHashMap<>());

	private static volatile Files files;

	/** @param all with the data of the new mods, which the world itself only reads later */
	private record Files(MinecraftServer server, ResourceManager all) {
	}

	private OpenWorld() {
	}

	/** @return what a world gives to those who ask for its files */
	public static ResourceManager files(MinecraftServer server, ResourceManager own) {
		Files now = files;
		return now == null || now.server != server || !server.isSameThread() ? own : now.all;
	}

	/** Mods find their own files when a world starts, but the open world reads its data again only after they have heard of it. */
	static void withFiles(MinecraftServer server, BitSet mods, Runnable action) {
		if (!MissedData.hasData(mods)) {
			action.run();
			return;
		}
		try (MultiPackResourceManager all = new MultiPackResourceManager(PackType.SERVER_DATA, packs(server.getPackRepository()))) {
			files = new Files(server, all);
			action.run();
		} finally {
			files = null;
		}
	}

	private static List<PackResources> packs(PackRepository repository) {
		Set<String> known = Set.copyOf(repository.getAvailableIds());
		repository.reload();
		List<Pack> packs = new ArrayList<>(repository.getSelectedPacks());
		for (Pack pack : repository.getAvailablePacks()) {
			if (!known.contains(pack.getId()) && !packs.contains(pack)) packs.add(pack);
		}
		//? if <26.3 {
		return packs.stream().map(Pack::open).toList();
		//?} else {
		/*return packs.stream().flatMap(Pack::open).toList();
		*///?}
	}

	static void prepare(MinecraftServer server, BitSet mods) {
		try {
			if (isNew("carpet", mods)) {
				Object commands = COMMANDS.get(server.getCommands());
				if (commands != null) LateObjects.write(server.getCommands(), "carpet$dispatcher", commands);
			}
			// it only tells a player's recipes about the world when the player is created
			if (isNew("nerb", mods)) {
				for (ServerPlayer player : server.getPlayerList().getPlayers()) LateObjects.write(player.getRecipeBook(), "nerb$server", server);
				//? if >=1.21.2
				server.getRecipeManager().finalizeRecipeLoading(server.getWorldData().enabledFeatures()); // its rules come from there
			}
			// a library that is new itself reads all of them when it hears about the world
			if (FabricLoader.getInstance().isModLoaded(LIBRARY) && !isNew(LIBRARY, mods)) readConfigs(server);
		} catch (ClassNotFoundException | NoSuchFieldException | NoSuchMethodException otherVersion) {
			LOG.info("A mod keeps its things for a world in another place: {}", otherVersion.toString());
		} catch (InvocationTargetException e) {
			LOG.warn("A new mod cannot read its settings for this world", e.getCause());
		} catch (ReflectiveOperationException e) {
			LOG.warn("A new mod may miss something of this world", e);
		}
	}

	private static boolean isNew(String mod, BitSet mods) {
		return FabricLoader.getInstance().isModLoaded(mod) && mods.get(Gates.gateOf(mod));
	}

	/** Settings of a world are read once when it starts. The ones that are there already stay as they are. */
	private static void readConfigs(MinecraftServer server) throws ReflectiveOperationException {
		Class<?> type = tracker();
		Object tracker = type.getField("INSTANCE").get(null);
		Map<?, ?> all = (Map<?, ?>) open(type, "configSets").get(tracker);
		Path folder = null;
		for (Map.Entry<?, ?> each : all.entrySet()) {
			if (!OF_A_WORLD.contains(each.getKey().toString())) continue;
			for (Object config : List.copyOf((Collection<?>) each.getValue())) {
				if (open(config.getClass(), "loadedConfig").get(config) != null) continue;
				if (folder == null) folder = folder(server);
				Method read = type.getDeclaredMethod("openConfig", config.getClass(), Path.class, Path.class);
				read.setAccessible(true);
				read.invoke(null, config, FabricLoader.getInstance().getConfigDir(), folder);
			}
		}
	}

	private static Class<?> tracker() throws ClassNotFoundException {
		for (String name : CONFIGS) {
			try {
				return Class.forName(name);
			} catch (ClassNotFoundException otherVersion) {
				// the next one
			}
		}
		throw new ClassNotFoundException(String.join(" or ", CONFIGS));
	}

	private static Path folder(MinecraftServer server) throws ReflectiveOperationException {
		Method find = Class.forName("fuzs.forgeconfigapiport.fabric.impl.handler.ServerLifecycleHandler").getDeclaredMethod("getServerConfigPath", MinecraftServer.class);
		find.setAccessible(true);
		return (Path) find.invoke(null, server);
	}

	private static Field open(Class<?> type, String name) throws NoSuchFieldException {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
