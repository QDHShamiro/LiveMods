package dev.qdhshamiro.livemods;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

/** What the player has chosen, kept in {@code config/livemods.json}. Belongs to the main thread of the game. */
public final class Settings {
	private static final Logger LOG = LogUtils.getLogger();
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** The content of the file. */
	private static final class Values {
		private boolean boost;
	}

	private final Path file;
	private final Values values;

	Settings(Path folder) {
		file = folder.resolve("livemods.json");
		values = read(file);
	}

	private static Values read(Path file) {
		if (Files.exists(file)) {
			try {
				Values values = GSON.fromJson(Files.readString(file), Values.class);
				if (values != null) return values;
			} catch (IOException | JsonParseException e) {
				LOG.warn("{} cannot be read, everything is back to normal: {}", file, e.toString());
			}
		}
		return new Values();
	}

	/** Whether LiveMods may change parts of the game that are already in use, see {@code Boost}. */
	public boolean boost() {
		return values.boost;
	}

	public void setBoost(boolean on) throws IOException {
		values.boost = on;
		Files.createDirectories(file.getParent());
		Files.writeString(file, GSON.toJson(values));
	}
}
