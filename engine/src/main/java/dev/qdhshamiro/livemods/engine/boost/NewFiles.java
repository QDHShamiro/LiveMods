package dev.qdhshamiro.livemods.engine.boost;

import java.io.Closeable;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.util.Annotations;

import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** The jars or folders of the mods that join. */
final class NewFiles implements Closeable {
	private final List<Path> roots = new ArrayList<>();
	private final List<FileSystem> jars = new ArrayList<>();

	NewFiles(Collection<Path> files) throws IOException {
		try {
			for (Path file : files) {
				if (Files.isDirectory(file)) {
					roots.add(file);
					continue;
				}
				FileSystem jar = FileSystems.newFileSystem(file);
				jars.add(jar);
				jar.getRootDirectories().forEach(roots::add);
			}
		} catch (IOException | RuntimeException e) {
			close();
			throw e;
		}
	}

	/** @param type internal name */
	boolean has(String type) {
		return roots.stream().anyMatch(root -> Files.exists(root.resolve(type + ".class")));
	}

	private byte[] code(String type) throws IOException {
		for (Path root : roots) {
			Path file = root.resolve(type + ".class");
			if (Files.exists(file)) return Files.readAllBytes(file);
		}
		throw new NoSuchFileException(type);
	}

	/** @param folder like {@code net/minecraft} */
	List<String> classesIn(String folder) throws IOException {
		List<String> types = new ArrayList<>();
		for (Path root : roots) {
			Path start = root.resolve(folder);
			if (!Files.isDirectory(start)) continue;
			try (Stream<Path> all = Files.walk(start)) {
				all.map(file -> root.relativize(file).toString().replace('\\', '/')).filter(name -> name.endsWith(".class"))
						.forEach(name -> types.add(name.substring(0, name.length() - ".class".length())));
			}
		}
		return types;
	}

	/** Waits for other threads that are loading one of their classes right now, so Mixin must not be locked. */
	void await() throws IOException {
		for (String name : classesIn("")) FabricLauncherBase.getLauncher().isClassLoaded(name.replace('/', '.'));
	}

	/**
	 * Waits for nobody. A thread that is loading one of the classes may wait for Mixin, which is locked here.
	 *
	 * @param passed classes that may be loaded any moment
	 * @return those of their classes that are loaded already, or nearly, and name one of these types
	 */
	Set<String> early(Set<String> types, Set<String> passed) throws IOException {
		Set<String> early = new HashSet<>();
		List<String> own = classesIn("");
		Set<String> loaded = Boost.loaded(new HashSet<>(own)).keySet();
		for (String name : own) {
			if ((loaded.contains(name) || passed.contains(name)) && !Collections.disjoint(Mentions.in(new ClassReader(code(name))).types(), types)) early.add(name);
		}
		return early;
	}

	/** @return internal names of the classes that these mixins change, except for those that only a mixin plugin names */
	Set<String> targets(List<MixinFile> mixins) throws IOException {
		Set<String> targets = new HashSet<>();
		for (MixinFile mixin : mixins) {
			for (Path root : roots) {
				Path config = root.resolve(mixin.name());
				if (!Files.isRegularFile(config)) continue;
				JsonElement folder;
				try (Reader reader = Files.newBufferedReader(config)) {
					folder = JsonParser.parseReader(reader).getAsJsonObject().get("package");
				} catch (JsonParseException | IllegalStateException e) {
					continue; // Mixin has better words for it
				}
				if (folder == null) continue;
				for (String type : classesIn(folder.getAsString().replace('.', '/'))) {
					ClassNode node = Reshaper.read(code(type), ClassReader.SKIP_CODE);
					AnnotationNode annotation = Annotations.getInvisible(node, Mixin.class);
					if (annotation == null) continue;
					for (Type target : Annotations.<Type>getValue(annotation, "value", true)) targets.add(target.getInternalName());
					for (String target : Annotations.<String>getValue(annotation, "targets", true)) targets.add(target.replace('.', '/'));
				}
			}
		}
		return targets;
	}

	/** @return all classes of the mods */
	List<ClassReader> classes() throws IOException {
		List<ClassReader> classes = new ArrayList<>();
		for (Path root : roots) {
			List<Path> files;
			try (Stream<Path> all = Files.walk(root)) {
				files = all.filter(file -> file.toString().endsWith(".class") && !root.relativize(file).startsWith("META-INF")).toList();
			}
			for (Path file : files) classes.add(new ClassReader(Files.readAllBytes(file)));
		}
		return classes;
	}

	/** Makes sure that none of their classes would fail later, when it is too late to say no. */
	void check(World world, LateTweaks tweaks) throws IOException, NotLiveException {
		Members members = new Members();
		for (ClassReader reader : classes()) {
			Mentions mentions = Mentions.in(reader);
			tweaks.check(members, reader, mentions.types());
			if (LateClasses.change(world, members, reader, mentions) != null && !Boost.isOn()) {
				throw new NotLiveException("It uses closed parts of the game, which needs Boost or a restart");
			}
		}
	}

	@Override
	public void close() throws IOException {
		for (FileSystem jar : jars) jar.close();
	}
}
