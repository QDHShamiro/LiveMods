package dev.qdhshamiro.livemods.engine.library;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonParseException;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.restart.Rescue;
import dev.qdhshamiro.livemods.engine.util.Json;

/**
 * Mods that have crashed the game while they joined it: those this computer has seen, known by their jar, and those that
 * crashed in the tests of LiveMods, known by id and version. They wait for the next start unless the player dares.
 */
final class CrashList {
	/** @param versions of the mod, {@code *} stands for all of them */
	private record Known(String id, List<String> versions, String reason) {
	}

	private record Shipped(List<Known> mods) {
	}

	private record Seen(List<Rescue.Mod> mods) {
	}

	private static final String SHIPPED = "/assets/livemods/crashed.json";
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");

	private final Path file;
	private final List<Known> shipped;

	CrashList(Path game) {
		this(game, shipped());
	}

	/** @param shipped the list that comes with LiveMods */
	CrashList(Path game, String shipped) {
		file = game.resolve("livemods/crashed.json");
		Shipped list = Json.SHORT.fromJson(shipped, Shipped.class);
		this.shipped = list == null || list.mods() == null ? List.of() : list.mods();
	}

	private static String shipped() {
		try (InputStream in = CrashList.class.getResourceAsStream(SHIPPED)) {
			if (in == null) return "";
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** @return why one of these jars should not join a running game */
	Optional<String> why(List<Path> jars) throws IOException {
		List<Rescue.Mod> seen = seen();
		for (Path jar : jars) {
			if (!seen.isEmpty()) {
				String hash = Rescue.hash(jar);
				if (seen.stream().anyMatch(mod -> hash.equals(mod.hash()))) return Optional.of("It crashed the game before");
			}
			if (shipped.isEmpty()) continue;
			JarInfo about = JarInfo.read(jar);
			for (Known known : shipped) {
				boolean isThis = about.id().equals(known.id()) && known.versions() != null && (known.versions().contains("*") || known.versions().contains(about.version()));
				if (isThis) return Optional.of(known.reason());
			}
		}
		return Optional.empty();
	}

	/** Remembers the mods of a rescue. */
	synchronized void add(List<Rescue.Mod> mods) {
		List<Rescue.Mod> all = new ArrayList<>(seen());
		all.removeIf(old -> mods.stream().anyMatch(mod -> mod.hash().equals(old.hash())));
		all.addAll(mods);
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, Json.PRETTY.toJson(new Seen(all)));
		} catch (IOException e) {
			LOG.warn("{} will be tried live again: {}", mods, e.toString());
		}
	}

	private synchronized List<Rescue.Mod> seen() {
		if (!Files.exists(file)) return List.of();
		try (Reader in = new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8)) {
			Seen seen = Json.SHORT.fromJson(in, Seen.class);
			return seen == null || seen.mods() == null ? List.of() : seen.mods();
		} catch (IOException | JsonParseException e) {
			LOG.warn("The list of mods that crashed the game cannot be read: {}", e.toString());
			return List.of();
		}
	}
}
