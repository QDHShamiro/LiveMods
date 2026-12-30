package dev.qdhshamiro.livemods.engine.library;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

/**
 * What a mod says about itself.
 *
 * @param links by what they lead to, for example {@code homepage}
 * @param names its id and everything it stands in for
 * @param needs ids of the mods it does not run without
 * @param icon  the path in the jar, empty if there is none
 */
public record JarInfo(String id, String name, String version, String summary, List<String> authors, Map<String, String> links, Set<String> names, Set<String> needs, String icon) {
	private static final String FILE = "fabric.mod.json";
	private static final int LARGEST_ICON = 4 << 20;

	static JarInfo of(ModMetadata mod) {
		Set<String> names = new LinkedHashSet<>(List.of(mod.getId()));
		names.addAll(mod.getProvides());
		Set<String> needs = new LinkedHashSet<>();
		mod.getDependencies().stream().filter(need -> need.getKind() == ModDependency.Kind.DEPENDS).forEach(need -> needs.add(need.getModId()));
		return new JarInfo(mod.getId(), mod.getName(), mod.getVersion().getFriendlyString(), mod.getDescription(), mod.getAuthors().stream().map(Person::getName).toList(),
				mod.getContact().asMap(), names, needs, mod.getIconPath(64).orElse(""));
	}

	/** @return ids of the mods in a jar and in the jars inside it, and what they stand in for */
	public static Set<String> names(Path jar) throws IOException {
		Set<String> names = new LinkedHashSet<>();
		names(Files.readAllBytes(jar), names);
		return names;
	}

	private static void names(byte[] jar, Set<String> names) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (entry.getName().equals(FILE)) {
					names.addAll(read(JsonParser.parseString(new String(zip.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject()).names());
				} else if (entry.getName().startsWith("META-INF/") && entry.getName().endsWith(".jar")) {
					names(zip.readAllBytes(), names);
				}
			}
		} catch (ZipException | JsonParseException | IllegalStateException e) {
			throw new IOException("A jar is damaged", e);
		}
	}

	/** @throws IOException with a reason for the player if this is not a mod */
	public static JarInfo read(Path jar) throws IOException {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry file = zip.getEntry(FILE);
			if (file == null) throw new IOException(jar.getFileName() + " is not a Fabric mod");
			try (Reader in = new InputStreamReader(zip.getInputStream(file), StandardCharsets.UTF_8)) {
				return read(JsonParser.parseReader(in).getAsJsonObject());
			}
		} catch (ZipException | JsonParseException | IllegalStateException e) {
			throw new IOException(jar.getFileName() + " is damaged", e);
		}
	}

	/** @return whether the author of this mod allows this version of Minecraft. Also if it says something nobody understands, the loader decides then */
	static boolean runsOn(Path jar, String game) throws IOException {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry file = zip.getEntry(FILE);
			if (file == null) return false;
			try (Reader in = new InputStreamReader(zip.getInputStream(file), StandardCharsets.UTF_8)) {
				if (!(JsonParser.parseReader(in).getAsJsonObject().get("depends") instanceof JsonObject depends) || depends.get("minecraft") == null) return true;
				JsonElement wanted = depends.get("minecraft");
				Version version = Version.parse(game);
				if (!(wanted instanceof JsonArray any)) return VersionPredicate.parse(wanted.getAsString()).test(version);
				for (JsonElement one : any) if (VersionPredicate.parse(one.getAsString()).test(version)) return true;
				return any.isEmpty();
			}
		} catch (VersionParsingException e) {
			return true;
		} catch (ZipException | JsonParseException | IllegalStateException | UnsupportedOperationException e) {
			throw new IOException(jar.getFileName() + " is damaged", e);
		}
	}

	private static JarInfo read(JsonObject json) throws JsonParseException {
		String id = text(json, "id");
		if (id.isEmpty()) throw new JsonParseException("no id");
		String name = text(json, "name");
		List<String> authors = new ArrayList<>();
		if (json.get("authors") instanceof JsonArray people) {
			for (JsonElement person : people) authors.add(person instanceof JsonObject about ? text(about, "name") : person.getAsString());
		}
		Map<String, String> links = new LinkedHashMap<>();
		if (json.get("contact") instanceof JsonObject contact) contact.keySet().forEach(key -> links.put(key, text(contact, key)));
		Set<String> names = new LinkedHashSet<>(List.of(id));
		if (json.get("provides") instanceof JsonArray provides) provides.forEach(other -> names.add(other.getAsString()));
		Set<String> needs = json.get("depends") instanceof JsonObject depends ? Set.copyOf(depends.keySet()) : Set.of();
		return new JarInfo(id, name.isEmpty() ? id : name, text(json, "version"), text(json, "description"), authors, links, names, needs, icon(json.get("icon")));
	}

	private static String text(JsonObject json, String key) {
		return json.get(key) != null && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : "";
	}

	/** There can be one, or one for each size. */
	private static String icon(JsonElement icon) {
		if (icon == null) return "";
		if (icon.isJsonPrimitive()) return icon.getAsString();
		String best = "";
		if (icon instanceof JsonObject sizes) for (String size : sizes.keySet()) best = text(sizes, size);
		return best;
	}

	static Optional<byte[]> icon(Path jar, String path) throws IOException {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry file = zip.getEntry(path.replaceFirst("^(\\./|/)+", ""));
			if (file == null) return Optional.empty();
			try (InputStream in = zip.getInputStream(file)) {
				return Optional.of(in.readNBytes(LARGEST_ICON));
			}
		}
	}
}
