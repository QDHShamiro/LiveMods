package dev.qdhshamiro.livemods.engine.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/** Which mods the player wants together, kept in {@code livemods/profiles.json}. Belongs to the main thread of the game. */
public final class Profiles {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String USUAL_PORT = ":25565";

	/**
	 * @param on      ids of the mods that go on
	 * @param off     ids of the mods that go off. Mods in neither set stay as they are, they are newer than the profile
	 * @param servers where this profile goes on by itself
	 */
	public record Profile(String name, Set<String> on, Set<String> off, Set<String> servers) {
		private boolean isComplete() {
			return name != null && on != null && off != null && servers != null;
		}

		Profile withServers(Set<String> others) {
			return new Profile(name, on, off, others);
		}
	}

	/** The content of the file. */
	private static final class Values {
		private List<Profile> profiles = new ArrayList<>();
		private Profile before;
	}

	private final Path file;
	private Values values = new Values();

	/** @param game folder of the game */
	public Profiles(Path game) {
		file = game.resolve("livemods/profiles.json");
		if (!Files.exists(file)) return;
		try {
			Values read = GSON.fromJson(Files.readString(file), Values.class);
			if (read != null && read.profiles != null && read.profiles.stream().allMatch(profile -> profile != null && profile.isComplete())) values = read;
			else LOG.error("{} is not complete, starting without profiles", file);
		} catch (IOException | JsonParseException e) {
			LOG.error("{} is not readable, starting without profiles", file, e);
		}
	}

	public List<Profile> all() {
		return List.copyOf(values.profiles);
	}

	/** Takes the place of the one with the same name, which keeps its servers. */
	public void save(String name, Set<String> on, Set<String> off) throws IOException {
		int place = indexOf(name);
		if (place < 0) values.profiles.add(new Profile(name, on, off, Set.of()));
		else values.profiles.set(place, new Profile(name, on, off, values.profiles.get(place).servers()));
		write();
	}

	public void delete(String name) throws IOException {
		values.profiles.removeIf(profile -> profile.name().equals(name));
		write();
	}

	/** A server belongs to one profile at most. */
	public void setServer(String name, String address, boolean on) throws IOException {
		String server = clean(address);
		values.profiles.replaceAll(profile -> {
			Set<String> servers = new LinkedHashSet<>(profile.servers());
			servers.remove(server);
			if (on && profile.name().equals(name)) servers.add(server);
			return profile.withServers(servers);
		});
		write();
	}

	private int indexOf(String name) {
		for (int i = 0; i < values.profiles.size(); i++) if (values.profiles.get(i).name().equals(name)) return i;
		return -1;
	}

	/**
	 * The player is about to join a server.
	 *
	 * @param now what is on and off right now, it comes back with {@link #leaves()}
	 * @return the profile that has to go on, if there is one
	 */
	public Optional<Profile> joins(String address, Profile now) throws IOException {
		String server = clean(address);
		Optional<Profile> wanted = values.profiles.stream().filter(profile -> profile.servers().contains(server)).findFirst();
		if (wanted.isPresent() && values.before == null) {
			values.before = now;
			write();
		}
		return wanted;
	}

	/** The player has left the server, or the game ended there the last time. @return what has to come back */
	public Optional<Profile> leaves() throws IOException {
		Profile before = values.before;
		if (before == null) return Optional.empty();
		values.before = null;
		write();
		return before.isComplete() ? Optional.of(before) : Optional.empty();
	}

	static String clean(String address) {
		String server = address.strip().toLowerCase(Locale.ROOT);
		if (server.endsWith(USUAL_PORT)) server = server.substring(0, server.length() - USUAL_PORT.length());
		return server.endsWith(".") ? server.substring(0, server.length() - 1) : server;
	}

	private void write() throws IOException {
		Files.createDirectories(file.getParent());
		Path fresh = file.resolveSibling("profiles.json.new");
		Files.writeString(fresh, GSON.toJson(values));
		Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
