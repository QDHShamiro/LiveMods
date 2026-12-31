package dev.qdhshamiro.livemods.part;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.MinecraftServer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.qdhshamiro.livemods.engine.boost.LateObjects;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import net.fabricmc.loader.api.FabricLoader;

/** What single mods and libraries need from a world before they hear that it starts. */
public final class OpenWorld {
	private static final Logger LOG = LoggerFactory.getLogger("livemods");
	private static final String CONFIGS = "net.neoforged.fml.config.ConfigTracker";
	private static final String LIBRARY = "forgeconfigapiport";
	/** The commands of a world as they were before the game has changed them into its own trees. Empty before 26.4. */
	public static final Map<Object, Object> COMMANDS = Collections.synchronizedMap(new WeakHashMap<>());

	private OpenWorld() {
	}

	static void prepare(MinecraftServer server, BitSet mods) {
		try {
			if (isNew("carpet", mods)) {
				Object commands = COMMANDS.get(server.getCommands());
				if (commands != null) LateObjects.write(server.getCommands(), "carpet$dispatcher", commands);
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
		Class<?> type = Class.forName(CONFIGS);
		Object tracker = type.getField("INSTANCE").get(null);
		Map<?, ?> all = (Map<?, ?>) open(type, "configSets").get(tracker);
		Path folder = null;
		for (Map.Entry<?, ?> each : all.entrySet()) {
			if (!each.getKey().toString().equals("SERVER")) continue;
			for (Object config : List.copyOf((Collection<?>) each.getValue())) {
				if (open(config.getClass(), "loadedConfig").get(config) != null) continue;
				if (folder == null) folder = folder(server);
				Method read = type.getDeclaredMethod("openConfig", config.getClass(), Path.class, Path.class);
				read.setAccessible(true);
				read.invoke(null, config, FabricLoader.getInstance().getConfigDir(), folder);
			}
		}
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
