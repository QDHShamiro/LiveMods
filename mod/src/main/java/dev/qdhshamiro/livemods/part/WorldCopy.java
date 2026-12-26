package dev.qdhshamiro.livemods.part;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** What a world is made of, as it was before the first new mod came into it. A mod can break how the game saves that. */
final class WorldCopy {
	private static final Logger LOG = LogUtils.getLogger();
	private static final String END = "_before_livemods";
	/** The second one has it since 26.1. */
	private static final List<String> FILES = List.of("level.dat", "data/minecraft/world_gen_settings.dat");
	private static final Set<Path> DONE = new HashSet<>();

	private WorldCopy() {
	}

	/** Only once for each world until the game ends, they are small. */
	static void make(MinecraftServer world) {
		Path folder = world.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
		if (!DONE.add(folder)) return;
		for (String each : FILES) {
			Path file = folder.resolve(each);
			if (!Files.exists(file)) continue;
			try {
				Files.copy(file, file.resolveSibling(file.getFileName() + END), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				LOG.warn("{} has no copy: {}", file, e.toString());
			}
		}
	}
}
