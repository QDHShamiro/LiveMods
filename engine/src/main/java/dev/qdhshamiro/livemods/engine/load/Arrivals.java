package dev.qdhshamiro.livemods.engine.load;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.util.LoaderUtil;

/**
 * The copies of the jars that are on their way into the game. A copy gets other class names if Java knows classes under
 * the old ones already: of a mod that is replaced, of a library that stays for those who use it while a newer one comes,
 * or of an earlier try. A mod that only uses such a library is rewritten to call the newest copy of it.
 */
final class Arrivals {
	/** The folder of a copy with other class names ends like this, with a number behind it. */
	private static final String RENAMED = "-lm";
	private static final AtomicInteger NUMBER = new AtomicInteger(1);

	/** What is inside one jar, and in the jars in it. */
	record Packed(String id, String version, byte[] content) {
	}

	private final Path copies;
	/** Those of the running mods that may come again. */
	private final Map<String, ModContainer> running;
	/** Ids of all running mods. */
	private final Set<String> inUse;
	/** By the id of a mod, the class path file of an earlier time. */
	private final Map<String, Path> onClassPath;
	/** Running mods that make room for the copy. */
	final Set<String> replaced = new LinkedHashSet<>();
	/** Running mods that stay, while a newer copy comes. */
	final Set<String> beside;
	/** Ids of the mods whose classes have other names than in their files. */
	final Set<String> renamed = new LinkedHashSet<>();
	/** Internal names of classes and what they are called in the newest copy, only from these jars. */
	final Map<String, String> names = new HashMap<>();

	Arrivals(Path copies, Map<String, ModContainer> running, Set<String> inUse, Map<String, Path> onClassPath, Set<String> beside) {
		this.copies = copies;
		this.running = running;
		this.inUse = Set.copyOf(inUse);
		this.onClassPath = onClassPath;
		this.beside = new LinkedHashSet<>(beside);
	}

	/**
	 * The same content always gets the same path, so a second try finds the classes of the first one. Only the copy of a
	 * mod that runs is another one each time.
	 *
	 * @param moved classes that have other names since an earlier join
	 * @return the copies by the jars they are made of, in the order of the jars
	 */
	Map<Path, Path> copy(Collection<Path> jars, Map<String, String> moved) throws IOException {
		Map<Path, Path> done = new LinkedHashMap<>();
		Map<Path, byte[]> later = new LinkedHashMap<>();
		for (Path jar : jars) {
			byte[] content = Files.readAllBytes(jar);
			ModContainer old = running.get(id(content));
			boolean isOwn = old != null || isTried(content);
			// the names these copies bring are needed first
			if (!isOwn && !holdsRenamed(content)) later.put(jar, content);
			else done.put(jar, rename(jar, content, old, isOwn, moved));
		}
		Map<String, String> all = new TreeMap<>(moved);
		all.putAll(names);
		for (Map.Entry<Path, byte[]> each : later.entrySet()) done.put(each.getKey(), point(each.getKey(), each.getValue(), all));
		Map<Path, Path> ordered = new LinkedHashMap<>();
		for (Path jar : jars) ordered.put(done.get(jar), jar.toAbsolutePath().normalize());
		return ordered;
	}

	private Path rename(Path jar, byte[] content, ModContainer old, boolean isOwn, Map<String, String> moved) throws IOException {
		int number = NUMBER.incrementAndGet();
		Path folder = Files.createDirectories(copies.resolve(hash(content) + RENAMED + number));
		Path part = Files.write(folder.resolve("part"), content);
		Path to = folder.resolve("renamed");
		if (old != null && !beside.contains(old.getMetadata().getId())) replaced.add(old.getMetadata().getId());
		if (isOwn) renamed.add(id(content));
		names.putAll(Renamer.rename(part, to, number, isOwn, inner -> isOwnAndChanged(inner, old) || isTried(inner) || isNewerCopy(inner), moved));
		Files.delete(part);
		return finish(to, folder, jar);
	}

	/** Its own classes keep their names, only what it calls of others may have moved. */
	private Path point(Path jar, byte[] content, Map<String, String> moved) throws IOException {
		Path folder = Files.createDirectories(copies.resolve(hash(content)));
		if (!moved.isEmpty()) {
			Path pointed = copies.resolve(hash(content) + RENAMED + 'p' + Integer.toHexString(moved.hashCode()));
			Optional<Path> earlier = jarIn(Files.createDirectories(pointed));
			if (earlier.isPresent()) {
				renamed.add(id(content));
				return earlier.get();
			}
			Path part = Files.write(pointed.resolve("part"), content);
			Path to = pointed.resolve("renamed");
			boolean isPointed = Renamer.point(part, to, moved);
			Files.delete(part);
			if (isPointed) {
				renamed.add(id(content));
				return finish(to, pointed, jar);
			}
			Files.deleteIfExists(to);
		}
		Optional<Path> earlier = jarIn(folder);
		if (earlier.isPresent()) return earlier.get();
		return finish(Files.write(folder.resolve("part"), content), folder, jar);
	}

	private static Optional<Path> jarIn(Path folder) throws IOException {
		try (Stream<Path> known = Files.list(folder)) {
			Path earlier = known.filter(each -> each.toString().endsWith(".jar")).findFirst().orElse(null);
			return earlier == null ? Optional.empty() : Optional.of(LoaderUtil.normalizeExistingPath(earlier));
		}
	}

	private static Path finish(Path part, Path folder, Path original) throws IOException {
		String name = original.getFileName().toString();
		String file = name.endsWith(".jar") && !name.startsWith(".") ? name : "mod.jar";
		return LoaderUtil.normalizeExistingPath(Files.move(part, folder.resolve(file), StandardCopyOption.ATOMIC_MOVE));
	}

	/** Whether a jar inside is another one than what runs, and only the outer mod has it. Then it comes again too. */
	private boolean isOwnAndChanged(byte[] jar, ModContainer outer) {
		if (outer == null) return false;
		try {
			ModContainer inner = running.get(id(jar));
			if (inner == null || !isInside(inner, outer)) return false;
			for (Path file : ((ModContainerImpl) inner).getCodeSourcePaths()) {
				if (Arrays.equals(Files.readAllBytes(file), jar)) return false;
			}
			String id = inner.getMetadata().getId();
			(beside.contains(outer.getMetadata().getId()) ? beside : replaced).add(id);
			renamed.add(id);
			return true;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Java knows the classes of an earlier try, but not from this file. What runs is no try, a new mod shares it. */
	private boolean isTried(byte[] jar) {
		try {
			String id = id(jar);
			Path earlier = inUse.contains(id) ? null : onClassPath.get(id);
			if (earlier == null || !Files.isRegularFile(earlier) || Arrays.equals(Files.readAllBytes(earlier), jar)) return false;
			renamed.add(id);
			return true;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Whether a jar inside is a newer copy of a library that stays, so it needs other names. */
	private boolean isNewerCopy(byte[] jar) {
		try {
			for (Packed each : packed(jar)) {
				if (each.content() != jar) continue;
				ModContainer old = beside.contains(each.id()) ? running.get(each.id()) : null;
				if (old == null || !isNewer(each.version(), old.getMetadata().getVersion())) return false;
				renamed.add(each.id());
				return true;
			}
			return false;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private boolean holdsRenamed(byte[] jar) throws IOException {
		List<Packed> found = packed(jar);
		for (Packed each : found.subList(Math.min(1, found.size()), found.size())) {
			if (isTried(each.content()) || isNewerCopy(each.content())) return true;
		}
		return false;
	}

	private static boolean isInside(ModContainer inner, ModContainer outer) {
		for (Optional<ModContainer> each = inner.getContainingMod(); each.isPresent(); each = each.get().getContainingMod()) {
			if (each.get().getMetadata().getId().equals(outer.getMetadata().getId())) return true;
		}
		return false;
	}

	/** Whether the first version is the higher one. False if nobody can tell. */
	static boolean isNewer(String version, Version than) {
		try {
			return Version.parse(version).compareTo(than) > 0;
		} catch (VersionParsingException e) {
			return false;
		}
	}

	/** The jar itself first, then those inside. Without the ones that are no mod. */
	static List<Packed> packed(byte[] jar) throws IOException {
		List<Packed> found = new ArrayList<>();
		List<byte[]> inner = new ArrayList<>();
		JsonObject about = null;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (entry.getName().equals("fabric.mod.json")) about = json(zip.readAllBytes());
				else if (entry.getName().startsWith("META-INF/") && entry.getName().endsWith(".jar")) inner.add(zip.readAllBytes());
			}
		}
		if (about != null) found.add(new Packed(text(about, "id"), text(about, "version"), jar));
		for (byte[] each : inner) found.addAll(packed(each));
		return found;
	}

	/** @return empty if this is no mod, the loader says then what is wrong */
	static String id(byte[] jar) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (!entry.getName().equals("fabric.mod.json")) continue;
				JsonObject about = json(zip.readAllBytes());
				return about == null ? "" : text(about, "id");
			}
		}
		return "";
	}

	private static JsonObject json(byte[] content) {
		try {
			return JsonParser.parseString(new String(content, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (JsonParseException | IllegalStateException e) {
			return null;
		}
	}

	private static String text(JsonObject about, String key) {
		JsonElement value = about.get(key);
		return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
	}

	private static String hash(byte[] content) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content), 0, 16);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java has it
		}
	}
}
