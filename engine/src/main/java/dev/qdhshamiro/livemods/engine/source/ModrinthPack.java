package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import com.google.gson.JsonParseException;

import dev.qdhshamiro.livemods.engine.source.Release.Channel;
import dev.qdhshamiro.livemods.engine.util.Json;

/** A modpack in the format of Modrinth, a {@code .mrpack}. */
public final class ModrinthPack {
	public static final String ENDING = ".mrpack";
	private static final String INDEX = "modrinth.index.json";
	/** The only places the format allows. */
	private static final Set<String> HOSTS = Set.of("cdn.modrinth.com", "github.com", "raw.githubusercontent.com", "gitlab.com");
	/** What a pack brings beside its mods. Its other files would change the game the player already has. */
	private static final List<String> EXTRAS = List.of("config/", "resourcepacks/", "shaderpacks/");

	/** Gets a file from the internet, see {@link Downloads}. */
	public interface Fetch {
		Path get(Release release, Path folder) throws IOException;
	}

	private record Index(String name, List<Entry> files, Map<String, String> dependencies) {
	}

	private record Entry(String path, Map<String, String> hashes, Map<String, String> env, List<String> downloads, long fileSize) {
		private boolean isComplete() {
			return path != null && hashes != null && downloads != null;
		}

		private boolean isForPlayers() {
			return env == null || !"unsupported".equals(env.get("client"));
		}
	}

	private ModrinthPack() {
	}

	/** @return what the pack calls itself */
	public static String name(Path pack) throws IOException {
		try (ZipFile zip = new ZipFile(pack.toFile())) {
			return index(zip, pack).name();
		} catch (ZipException e) {
			throw new IOException(pack.getFileName() + " is damaged", e);
		}
	}

	/**
	 * Gets everything in it. A file the game already has stays as it is.
	 *
	 * @param mods folder for its mods, which nobody else uses
	 * @param game folder of the game
	 * @param step hears how far it is
	 */
	public static void unpack(Path pack, Path mods, Path game, Fetch fetch, Consumer<String> step) throws IOException {
		try (ZipFile zip = new ZipFile(pack.toFile())) {
			Index index = index(zip, pack);
			Files.createDirectories(mods);
			List<Entry> files = index.files().stream().filter(Entry::isForPlayers).filter(file -> kindOf(file.path()) != null).toList();
			List<String> done = Collections.synchronizedList(new ArrayList<>());
			try {
				files.parallelStream().forEach(file -> {
					try {
						get(file, mods, game, fetch);
					} catch (IOException e) {
						throw new UncheckedIOException(e);
					}
					done.add(file.path());
					step.accept("Getting " + index.name() + ", " + done.size() + " of " + files.size());
				});
			} catch (UncheckedIOException e) {
				throw e.getCause();
			}
			for (String folder : List.of("client-overrides/", "overrides/")) {
				for (ZipEntry entry : Collections.list(zip.entries())) {
					if (!entry.isDirectory() && entry.getName().startsWith(folder)) extract(zip, entry, entry.getName().substring(folder.length()), mods, game);
				}
			}
		} catch (ZipException e) {
			throw new IOException(pack.getFileName() + " is damaged", e);
		}
	}

	private static Index index(ZipFile zip, Path pack) throws IOException {
		ZipEntry entry = zip.getEntry(INDEX);
		if (entry == null) throw new IOException(pack.getFileName() + " is not a Modrinth pack");
		try (Reader in = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
			Index index = Json.SHORT.fromJson(in, Index.class);
			if (index == null || index.files() == null || !index.files().stream().allMatch(file -> file != null && file.isComplete())) throw new IOException(pack.getFileName() + " is damaged");
			Map<String, String> needs = index.dependencies() == null ? Map.of() : index.dependencies();
			if (needs.containsKey("forge") || needs.containsKey("neoforge")) throw new IOException(pack.getFileName() + " is not for Fabric");
			String file = pack.getFileName().toString();
			String name = index.name() == null || index.name().isBlank() ? file.substring(0, file.length() - ENDING.length()) : index.name().strip();
			return new Index(name, index.files(), needs);
		} catch (JsonParseException e) {
			throw new IOException(pack.getFileName() + " is damaged", e);
		}
	}

	private static Kind kindOf(String path) {
		if (path.startsWith("mods/")) return path.endsWith(".jar") ? Kind.MOD : null;
		return path.startsWith("resourcepacks/") ? Kind.RESOURCE_PACK : path.startsWith("shaderpacks/") ? Kind.SHADER : null;
	}

	private static void get(Entry file, Path mods, Path game, Fetch fetch) throws IOException {
		Kind kind = kindOf(file.path());
		URI address = null;
		for (String one : file.downloads()) {
			URI next = Web.address(one);
			if (address == null && next.getHost() != null && HOSTS.contains(next.getHost().toLowerCase(Locale.ROOT))) address = next;
		}
		String name = Downloads.safeName(file.path(), kind);
		if (address == null) throw new IOException(name + " comes from a place that packs may not use");
		Map<String, String> hashes = new LinkedHashMap<>();
		if (file.hashes().get("sha512") != null) hashes.put("SHA-512", file.hashes().get("sha512"));
		if (file.hashes().get("sha1") != null) hashes.put("SHA-1", file.hashes().get("sha1"));
		if (hashes.isEmpty()) throw new IOException(name + " has no checksum");
		Path folder = kind == Kind.MOD ? mods : game.resolve(kind == Kind.SHADER ? "shaderpacks" : "resourcepacks");
		if (Files.exists(folder.resolve(name))) return;
		fetch.get(new Release("The pack", "", kind, "", Channel.RELEASE, Instant.EPOCH, name, address, address, file.fileSize(), hashes, List.of()), folder);
	}

	/** The names come from a stranger and must not lead out of their folder. */
	private static void extract(ZipFile zip, ZipEntry entry, String path, Path mods, Path game) throws IOException {
		boolean isMod = path.startsWith("mods/") && path.endsWith(".jar");
		if (!isMod && EXTRAS.stream().noneMatch(path::startsWith)) return;
		Path root = (isMod ? mods : game.resolve(path.substring(0, path.indexOf('/')))).toAbsolutePath().normalize();
		Path target;
		try {
			target = isMod ? root.resolve(Downloads.safeName(path, Kind.MOD)) : root.resolve(path.substring(path.indexOf('/') + 1)).normalize();
		} catch (InvalidPathException e) {
			return;
		}
		if (!target.startsWith(root) || target.equals(root) || Files.exists(target)) return;
		Files.createDirectories(target.getParent());
		Files.copy(zip.getInputStream(entry), target);
	}
}
