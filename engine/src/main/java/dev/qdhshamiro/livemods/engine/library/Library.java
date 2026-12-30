package dev.qdhshamiro.livemods.engine.library;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;

import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.engine.profile.Profiles.Origin;
import dev.qdhshamiro.livemods.engine.source.Modrinth;
import dev.qdhshamiro.livemods.engine.source.Release;

/** Every mod the player has, running or not. Reads files, so it does not belong on the main thread of the game. */
public final class Library {
	/** A copy that takes longer than this is not a copy any more. */
	private static final long SETTLED = 10_000;

	public enum Place {
		/** The game runs it. It can still be off. */
		LOADED,
		/** Its jar is in the folder for mods, but it does not run. */
		WAITING,
		/** Its jar has a name the loader ignores. */
		STORED
	}

	/**
	 * @param jar     null if it runs from somewhere else, or came inside another mod
	 * @param inside  names of the mods it brings along
	 * @param problem why it can never run, null if it can
	 */
	public record Item(JarInfo about, Place place, Path jar, List<String> inside, String problem) {
		public String id() {
			return about.id();
		}

		/** Unlike the id there is only one of these. */
		public String key() {
			return place == Place.LOADED ? id() : jar.toString();
		}
	}

	private record Seen(FileTime changed, long size, JarInfo about, String problem) {
	}

	private record Hashed(FileTime changed, long size, String sha1) {
	}

	private final Path folder;
	private final Map<Path, Seen> seen = new HashMap<>();
	private final Map<Path, Hashed> hashes = new HashMap<>();

	/** @param game folder of the game */
	public Library(Path game) {
		folder = game.toAbsolutePath().normalize().resolve("mods");
	}

	/** @return running mods first, then the others, each by name */
	public synchronized List<Item> scan() throws IOException {
		List<Item> items = new ArrayList<>();
		Set<Path> running = new HashSet<>();
		Map<String, List<String>> inside = new HashMap<>();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			mod.getContainingMod().ifPresent(outer -> inside.computeIfAbsent(outer.getMetadata().getId(), id -> new ArrayList<>()).add(mod.getMetadata().getName()));
		}
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			if (mod.getMetadata().getType().equals("builtin") || mod.getContainingMod().isPresent()) continue;
			Path jar = jarOf(mod).orElse(null);
			if (jar != null) running.add(jar);
			items.add(new Item(JarInfo.of(mod.getMetadata()), Place.LOADED, jar, List.copyOf(inside.getOrDefault(mod.getMetadata().getId(), List.of())), null));
		}
		for (Path file : files()) {
			boolean stored = isStored(file);
			if (running.contains(file) || !stored && !file.toString().endsWith(".jar")) continue;
			Seen about = look(file);
			if (about != null) items.add(new Item(about.about(), stored ? Place.STORED : Place.WAITING, file, List.of(), about.problem()));
		}
		items.sort(Comparator.comparing(Item::place).thenComparing(item -> item.about().name().toLowerCase(Locale.ROOT)));
		return List.copyOf(items);
	}

	private static Optional<Path> jarOf(ModContainer mod) {
		if (mod.getOrigin().getKind() != ModOrigin.Kind.PATH || mod.getOrigin().getPaths().size() != 1) return Optional.empty();
		return Optional.of(mod.getOrigin().getPaths().get(0).toAbsolutePath().normalize());
	}

	private static boolean isStored(Path file) {
		return file.toString().endsWith(".jar" + Changes.STORED);
	}

	private List<Path> files() throws IOException {
		if (!Files.isDirectory(folder)) return List.of();
		try (Stream<Path> all = Files.list(folder)) {
			List<Path> files = all.filter(file -> !file.getFileName().toString().startsWith(".")).toList();
			seen.keySet().retainAll(files);
			return files;
		}
	}

	/** @return null while somebody still writes the file */
	private Seen look(Path file) throws IOException {
		BasicFileAttributes now = Files.readAttributes(file, BasicFileAttributes.class);
		Seen before = seen.get(file);
		if (before != null && before.changed().equals(now.lastModifiedTime()) && before.size() == now.size()) return before;
		try {
			before = new Seen(now.lastModifiedTime(), now.size(), JarInfo.read(file), null);
		} catch (IOException e) {
			if (System.currentTimeMillis() - now.lastModifiedTime().toMillis() < SETTLED) return null;
			String name = file.getFileName().toString();
			before = new Seen(now.lastModifiedTime(), now.size(), new JarInfo(name, name, "", "", List.of(), Map.of(), Set.of(), Set.of(), ""), e.getMessage());
		}
		seen.put(file, before);
		return before;
	}

	/** Jars with names the loader ignores, by the id of their mod. */
	Map<String, Path> stored() throws IOException {
		Map<String, Path> stored = new HashMap<>();
		for (Item item : scan()) {
			if (item.place() == Place.STORED && item.problem() == null) item.about().names().forEach(name -> stored.putIfAbsent(name, item.jar()));
		}
		return stored;
	}

	/** The picture as it is in the jar, empty if it has none. */
	public Optional<byte[]> icon(Item item) throws IOException {
		if (item.about().icon().isEmpty()) return Optional.empty();
		if (item.place() != Place.LOADED) return JarInfo.icon(item.jar(), item.about().icon());
		Optional<Path> file = FabricLoader.getInstance().getModContainer(item.id()).flatMap(mod -> mod.findPath(item.about().icon()));
		return file.isEmpty() ? Optional.empty() : Optional.of(Files.readAllBytes(file.get()));
	}

	/** @return the projects of the mods that run, as far as Modrinth knows them */
	public Set<String> projects(Modrinth modrinth) throws IOException {
		return modrinth.identify(running().keySet()).values().stream().map(Release::project).collect(Collectors.toSet());
	}

	/** @return newer versions, by the id of the mod */
	public Map<String, Release> updates(Modrinth modrinth, String game) throws IOException {
		Map<String, String> running = running();
		Map<String, Release> updates = new HashMap<>();
		modrinth.updates(running.keySet(), game).forEach((hash, release) -> updates.put(running.get(hash), release));
		return updates;
	}

	/** @return the SHA-1 of the jars of running mods, by the id of the mod */
	public Map<String, String> hashes() throws IOException {
		Map<String, String> hashes = new HashMap<>();
		running().forEach((sha1, mod) -> hashes.put(mod, sha1));
		return hashes;
	}

	/**
	 * The mods in the folder of another launcher.
	 *
	 * @param on      by their id
	 * @param off     ids of those the player has turned off there
	 * @param strange files that are no Fabric mods
	 */
	public record Folder(Map<String, Origin> on, Set<String> off, List<String> strange) {
	}

	public static Folder read(Path mods) throws IOException {
		Folder found = new Folder(new LinkedHashMap<>(), new HashSet<>(), new ArrayList<>());
		List<Path> files;
		try (Stream<Path> all = Files.list(mods)) {
			files = all.filter(file -> file.toString().endsWith(".jar") || isStored(file)).sorted().toList();
		}
		for (Path file : files) {
			try {
				String id = JarInfo.read(file).id();
				if (id.equals("livemods")) continue;
				if (isStored(file)) found.off().add(id);
				else found.on().put(id, new Origin(sha1(file), file.toAbsolutePath().normalize().toString()));
			} catch (IOException e) {
				found.strange().add(file.getFileName().toString());
			}
		}
		found.off().removeAll(found.on().keySet());
		return found;
	}

	/** Ids of the mods with a jar in the folder, by the SHA-1 of that jar. */
	private synchronized Map<String, String> running() throws IOException {
		Map<String, String> ids = new LinkedHashMap<>();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			Path jar = jarOf(mod).orElse(null);
			if (jar == null || !jar.startsWith(folder) || !Files.isRegularFile(jar)) continue;
			BasicFileAttributes now = Files.readAttributes(jar, BasicFileAttributes.class);
			Hashed known = hashes.get(jar);
			if (known == null || !known.changed().equals(now.lastModifiedTime()) || known.size() != now.size()) {
				known = new Hashed(now.lastModifiedTime(), now.size(), sha1(jar));
				hashes.put(jar, known);
			}
			ids.put(known.sha1(), mod.getMetadata().getId());
		}
		return ids;
	}

	static String sha1(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file); DigestInputStream digest = new DigestInputStream(in, MessageDigest.getInstance("SHA-1"))) {
			digest.transferTo(OutputStream.nullOutputStream());
			return HexFormat.of().formatHex(digest.getMessageDigest().digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java has it
		}
	}
}
