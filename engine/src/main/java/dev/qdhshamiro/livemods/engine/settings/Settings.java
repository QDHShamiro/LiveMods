package dev.qdhshamiro.livemods.engine.settings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/** What the player has chosen, kept in {@code config/livemods.json}. Belongs to the main thread of the game. */
public final class Settings {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** The content of the file. */
	private static final class Values {
		private boolean boost;
		private boolean watch = true;
		private String curseForgeKey = "";
	}

	private final Path file;
	private final Values values;

	/** @param folder for the settings of all mods */
	public Settings(Path folder) {
		file = folder.resolve("livemods.json");
		values = read(file);
	}

	private static Values read(Path file) {
		if (Files.exists(file)) {
			try {
				Values values = GSON.fromJson(Files.readString(file), Values.class);
				if (values != null) return values;
			} catch (IOException | JsonParseException e) {
				LOG.warn("{} cannot be read, everything is back to normal: {}", file, e.getClass().getSimpleName()); // the message could show the key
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
		write();
	}

	/** Whether to tell the player about new files in the folder for mods. */
	public boolean watch() {
		return values.watch;
	}

	public void setWatch(boolean on) throws IOException {
		values.watch = on;
		write();
	}

	/** Secret, never show or log it. Empty if there is none. */
	public String curseForgeKey() {
		return values.curseForgeKey == null ? "" : values.curseForgeKey;
	}

	public void setCurseForgeKey(String key) throws IOException {
		values.curseForgeKey = key.strip();
		write();
	}

	private void write() throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, GSON.toJson(values));
	}
}
