package dev.qdhshamiro.livemods.engine.load;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * Writes a jar again with other names for all its classes, {@code a/b/C} becomes {@code a/b/C$lm2}. Java never lets go of
 * a class, so this is how a mod that runs can come a second time. The classes stay in their packages.
 */
final class Renamer extends Remapper {
	private static final String FILE = "fabric.mod.json";
	private static final String SERVICES = "META-INF/services/";
	private static final String CLASS = ".class";
	private static final Pattern VERSIONED = Pattern.compile("^META-INF/versions/\\d+/");
	private static final Pattern SIGNATURE = Pattern.compile("META-INF/[^/]*\\.(SF|RSA|DSA|EC)");
	private static final Pattern DESCRIPTOR = Pattern.compile("(?<=L)[^;<>()\\[\\]:. ]+(?=[;<])");
	private static final Pattern WORD = Pattern.compile("\\S+");

	/** By internal name. */
	private final Map<String, String> classes = new HashMap<>();
	private final String mark;
	/** What the mixins add to the classes of the game, by mixin. The old copy may have left fields of the same name there. */
	private final Map<String, Set<String>> added = new HashMap<>();

	private Renamer(Set<String> names, int number) {
		super(Opcodes.ASM9);
		mark = "$lm" + number;
		for (String name : names) classes.put(name, marked(name, names));
	}

	/**
	 * @param to     does not exist yet
	 * @param number another one for each copy of the same mod
	 * @param too    which of the jars inside get other names as well. The others stay as they are
	 */
	static void rename(Path from, Path to, int number, Predicate<byte[]> too) throws IOException {
		Jar jar = Jar.read(Files.readAllBytes(from), too);
		Set<String> names = new HashSet<>();
		jar.collect(names);
		try {
			Files.write(to, new Renamer(names, number).write(jar));
		} catch (JsonParseException | IllegalStateException | IllegalArgumentException e) {
			throw new IOException(from.getFileName() + " cannot be renamed", e);
		}
	}

	/** Behind the outer class, so that {@code C$1} of the new copy is not the {@code C$1} of the old one. */
	private String marked(String name, Set<String> names) {
		int start = name.lastIndexOf('/') + 2;
		for (int at = name.indexOf('$', start); at >= 0; at = name.indexOf('$', at + 1)) {
			if (names.contains(name.substring(0, at))) return name.substring(0, at) + mark + name.substring(at);
		}
		return name + mark;
	}

	/** A jar in memory. Those inside that get new names too are read, all others are just files. */
	private record Jar(Map<String, byte[]> files, Map<String, Jar> inner) {
		static Jar read(byte[] content, Predicate<byte[]> too) throws IOException {
			Jar jar = new Jar(new LinkedHashMap<>(), new HashMap<>());
			try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
				for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
					byte[] file = zip.readAllBytes();
					jar.files.put(entry.getName(), file);
					if (entry.getName().endsWith(".jar") && too.test(file)) jar.inner.put(entry.getName(), read(file, too));
				}
			}
			return jar;
		}

		void collect(Set<String> names) {
			for (String file : files.keySet()) {
				String name = VERSIONED.matcher(file).replaceFirst("");
				if (name.endsWith(CLASS) && !name.endsWith("-info" + CLASS)) names.add(name.substring(0, name.length() - CLASS.length()));
			}
			inner.values().forEach(jar -> jar.collect(names));
		}
	}

	private byte[] write(Jar jar) throws IOException {
		Map<String, byte[]> files = new LinkedHashMap<>(jar.files);
		for (var each : jar.inner.entrySet()) files.put(each.getKey(), write(each.getValue()));
		Map<String, String> moved = describe(files);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
			Set<String> written = new HashSet<>();
			for (var each : files.entrySet()) {
				String file = each.getKey();
				if (SIGNATURE.matcher(file).matches()) continue;
				String name = moved.getOrDefault(file, fileName(file));
				if (!written.add(name)) continue;
				zip.putNextEntry(new ZipEntry(name));
				zip.write(content(file, each.getValue()));
			}
		}
		return bytes.toByteArray();
	}

	private String fileName(String file) {
		if (file.startsWith(SERVICES)) return SERVICES + text(file.substring(SERVICES.length()));
		if (!file.endsWith(CLASS)) return file;
		Matcher version = VERSIONED.matcher(file);
		String front = version.find() ? version.group() : "";
		String name = file.substring(front.length(), file.length() - CLASS.length());
		return front + map(name) + CLASS;
	}

	private byte[] content(String file, byte[] content) throws IOException {
		if (file.endsWith(CLASS)) return renamed(content);
		if (file.startsWith(SERVICES)) return words(content);
		if (file.equals("META-INF/MANIFEST.MF")) return unsigned(content);
		return content;
	}

	/**
	 * Rewrites the files that the loader and Mixin read. Those of Mixin get new names, because it knows the old ones and
	 * would find the files of the old jar first.
	 *
	 * @return the files that have new names now, by their old ones
	 */
	private Map<String, String> describe(Map<String, byte[]> files) {
		Map<String, String> moved = new HashMap<>();
		if (!files.containsKey(FILE)) return moved;
		JsonObject about = json(files.get(FILE));
		if (about.get("mixins") instanceof JsonArray configs) {
			for (int i = 0; i < configs.size(); i++) {
				JsonElement entry = configs.get(i);
				boolean isPlain = entry.isJsonPrimitive();
				String old = (isPlain ? entry : entry.getAsJsonObject().get("config")).getAsString();
				if (!files.containsKey(old)) continue;
				String name = marked(old);
				moved.put(old, name);
				if (isPlain) configs.set(i, new JsonPrimitive(name));
				else entry.getAsJsonObject().addProperty("config", name);
				config(files, old, moved);
			}
		}
		for (String key : List.of("accessWidener", "classTweaker")) {
			if (about.get(key) instanceof JsonPrimitive tweaks && files.containsKey(tweaks.getAsString())) {
				files.put(tweaks.getAsString(), words(files.get(tweaks.getAsString())));
			}
		}
		files.put(FILE, bytes(walk(about)));
		return moved;
	}

	private void config(Map<String, byte[]> files, String file, Map<String, String> moved) {
		JsonObject config = walk(json(files.get(file))).getAsJsonObject();
		String home = config.get("package") instanceof JsonPrimitive name ? name.getAsString() + '.' : "";
		for (String side : List.of("mixins", "client", "server")) {
			if (!(config.get(side) instanceof JsonArray mixins)) continue;
			for (int i = 0; i < mixins.size(); i++) {
				String full = (home + mixins.get(i).getAsString()).replace('.', '/');
				mixins.set(i, new JsonPrimitive(map(full).replace('/', '.').substring(home.length())));
				byte[] code = files.get(full + CLASS);
				if (code != null) added.put(full, ownFields(code));
			}
		}
		if (config.get("refmap") instanceof JsonPrimitive refmap && files.containsKey(refmap.getAsString())) {
			String old = refmap.getAsString();
			String name = moved.computeIfAbsent(old, this::marked);
			config.addProperty("refmap", name);
			files.put(old, bytes(walk(json(files.get(old)))));
		}
		files.put(file, bytes(config));
	}

	private String marked(String file) {
		String end = ".json";
		return file.endsWith(end) ? file.substring(0, file.length() - end.length()) + '.' + mark.substring(1) + end : file + '.' + mark.substring(1);
	}

	private static JsonObject json(byte[] content) {
		return JsonParser.parseString(new String(content, StandardCharsets.UTF_8)).getAsJsonObject();
	}

	private static byte[] bytes(JsonElement json) {
		return json.toString().getBytes(StandardCharsets.UTF_8);
	}

	/** Every name of a class, as a key or a value. */
	private JsonElement walk(JsonElement json) {
		if (json instanceof JsonObject object) {
			JsonObject next = new JsonObject();
			object.entrySet().forEach(each -> next.add(text(each.getKey()), walk(each.getValue())));
			return next;
		}
		if (json instanceof JsonArray array) {
			JsonArray next = new JsonArray();
			array.forEach(each -> next.add(walk(each)));
			return next;
		}
		if (!(json instanceof JsonPrimitive value) || !value.isString()) return json;
		String text = value.getAsString();
		int member = text.indexOf("::");
		return new JsonPrimitive(member < 0 ? text(text) : text(text.substring(0, member)) + text.substring(member));
	}

	/** Without those that only stand for one of the class of the game. */
	private static Set<String> ownFields(byte[] code) {
		ClassNode mixin = new ClassNode();
		new ClassReader(code).accept(mixin, ClassReader.SKIP_CODE);
		Set<String> fields = new HashSet<>();
		for (FieldNode field : mixin.fields) {
			boolean isShadow = Stream.of(field.visibleAnnotations, field.invisibleAnnotations).filter(Objects::nonNull).flatMap(List::stream)
					.anyMatch(annotation -> annotation.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;"));
			if (!isShadow) fields.add(field.name + ':' + field.desc);
		}
		return fields;
	}

	private byte[] words(byte[] content) {
		Matcher word = WORD.matcher(new String(content, StandardCharsets.UTF_8));
		return word.replaceAll(found -> Matcher.quoteReplacement(text(found.group()))).getBytes(StandardCharsets.UTF_8);
	}

	/** Without what a signature has noted about single files. */
	private static byte[] unsigned(byte[] content) throws IOException {
		Manifest manifest = new Manifest(new ByteArrayInputStream(content));
		manifest.getEntries().clear();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		manifest.write(bytes);
		return bytes.toByteArray();
	}

	private byte[] renamed(byte[] code) {
		ClassWriter writer = new ClassWriter(0);
		new ClassReader(code).accept(new ClassRemapper(writer, this) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
				if ((access & Opcodes.ACC_NATIVE) != 0) throw new IllegalStateException("the native code of " + name + " only knows the name the class has");
				return super.visitMethod(access, name, desc, signature, exceptions);
			}
		}, 0);
		return writer.toByteArray();
	}

	@Override
	public String map(String name) {
		return classes.getOrDefault(name, name);
	}

	@Override
	public Object mapValue(Object value) {
		return value instanceof String text ? text(text) : super.mapValue(value);
	}

	@Override
	public String mapFieldName(String owner, String name, String desc) {
		return added.getOrDefault(owner, Set.of()).contains(name + ':' + desc) ? name + mark : name;
	}

	/** The simple names do not change. */
	@Override
	public String mapInnerClassName(String name, String owner, String inner) {
		return inner;
	}

	/**
	 * A string that is the name of a class, with dots or slashes, or its file, or one with descriptors in it. Names of
	 * classes without a package are words like any other.
	 */
	private String text(String text) {
		if (text.indexOf('/') >= 0 || text.indexOf('.') >= 0) {
			String known = classes.get(text);
			if (known != null) return known;
			known = text.indexOf('/') < 0 ? classes.get(text.replace('.', '/')) : null;
			if (known != null) return known.replace('/', '.');
			if (text.endsWith(CLASS)) {
				int start = text.startsWith("/") ? 1 : 0;
				known = classes.get(text.substring(start, text.length() - CLASS.length()));
				if (known != null) return text.substring(0, start) + known + CLASS;
			}
		}
		if (text.indexOf(';') < 0) return text;
		List<String> parts = new ArrayList<>();
		Matcher found = DESCRIPTOR.matcher(text);
		int end = 0;
		while (found.find()) {
			parts.add(text.substring(end, found.start()));
			parts.add(map(found.group()));
			end = found.end();
		}
		parts.add(text.substring(end));
		return String.join("", parts);
	}
}
