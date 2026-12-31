package dev.qdhshamiro.livemods.part;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * Forge Config API Port reads the settings that belong to a world when the world opens. Mods that join later ask for
 * theirs in the next tick already.
 */
public final class LateConfigs extends LatePart {
	private static final Logger LOG = LogUtils.getLogger();
	private static final String LIBRARY = "forgeconfigapiport";

	@Override
	public String name() {
		return "configs";
	}

	/** Some mods copy their settings when they hear that these have been read, so they have to be on by now. */
	@Override
	void tell(Minecraft client, BitSet mods) {
		if (client.level == null || !FabricLoader.getInstance().isModLoaded(LIBRARY)) return;
		try {
			Class<?> tracker = Class.forName("net.neoforged.fml.config.ConfigTracker");
			int library = ModOwners.of(tracker);
			if (library >= 0 && mods.get(library)) return; // it hears about the world itself in a moment and reads everything
			read(client.getSingleplayerServer(), tracker);
		} catch (ReflectiveOperationException | IOException | RuntimeException e) {
			LOG.warn("The settings of new mods for this world are not there before it opens again", e);
		}
	}

	/** The library always reads all settings of a kind, so it only sees those that it has not read yet. */
	private static void read(MinecraftServer world, Class<?> tracker) throws ReflectiveOperationException, IOException {
		Object all = tracker.getField("INSTANCE").get(null);
		Field field = tracker.getDeclaredField("configSets");
		field.setAccessible(true);
		@SuppressWarnings("unchecked")
		Map<Object, Set<Object>> kinds = (Map<Object, Set<Object>>) field.get(all);
		Object server = Class.forName("net.neoforged.fml.config.ModConfig$Type").getField("SERVER").get(null);
		Set<Object> configs = kinds.get(server);
		if (configs == null) return;
		Set<Object> unread = Collections.synchronizedSet(new LinkedHashSet<>());
		for (Object config : Set.copyOf(configs)) {
			if (content(config) == null) unread.add(config);
		}
		if (unread.isEmpty()) return;
		kinds.put(server, unread);
		try {
			if (world == null) {
				tracker.getMethod("loadDefaultServerConfigs").invoke(all);
				return;
			}
			Path folder = Files.createDirectories(world.getWorldPath(LevelResource.ROOT).resolve("serverconfig"));
			for (Method method : tracker.getMethods()) {
				if (!method.getName().equals("loadConfigs")) continue;
				if (method.getParameterCount() == 3) {
					method.invoke(all, server, FabricLoader.getInstance().getConfigDir(), folder);
					return;
				}
			}
			tracker.getMethod("loadConfigs", server.getClass(), Path.class).invoke(all, server, folder);
		} finally {
			kinds.put(server, configs);
		}
	}

	private static Object content(Object config) throws ReflectiveOperationException {
		try {
			return config.getClass().getMethod("getLoadedConfig").invoke(config);
		} catch (NoSuchMethodException older) {
			return config.getClass().getMethod("getConfigData").invoke(config);
		}
	}
}
