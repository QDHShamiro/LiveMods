package dev.qdhshamiro.livemods.engine.boost;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;

import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

/**
 * Lets LiveMods change classes that are already loaded. Only on when the player wants it. It uses the same agent every
 * profiler uses, started from inside the game, so nothing has to be typed into the launcher.
 */
public final class Boost {
	private static Instrumentation instrumentation;

	private Boost() {
	}

	public static synchronized boolean isOn() {
		return instrumentation != null;
	}

	/**
	 * @param folder where the small agent file may stay
	 * @throws IOException if this Java does not allow it, for example because it was started with {@code -XX:-EnableDynamicAgentLoading}
	 */
	public static synchronized void start(Path folder) throws IOException {
		if (instrumentation != null) return;
		Path agent = writeAgent(folder);
		int result;
		try {
			result = startAgent(agent);
		} catch (LinkageError | RuntimeException e) {
			throw new IOException("Java did not start the agent", e);
		}
		if (!(System.getProperties().remove(BoostAgent.KEY) instanceof Instrumentation started)) {
			throw new IOException("Java did not start the agent, code " + result);
		}
		if (!started.isRedefineClassesSupported() || !started.isRetransformClassesSupported()) {
			throw new IOException("This Java cannot change loaded classes");
		}
		started.addTransformer(new LateClasses());
		instrumentation = started;
	}

	/** What the attach service of Java does, but that one refuses to work on its own process. */
	private static int startAgent(Path agent) {
		Path libraries = Path.of(System.getProperty("java.home")).resolve(Platform.isWindows() ? "bin" : "lib");
		PointerByReference vm = new PointerByReference();
		IntByReference count = new IntByReference();
		NativeLibrary.getInstance(libraries.resolve("server").resolve(System.mapLibraryName("jvm")).toString())
				.getFunction("JNI_GetCreatedJavaVMs").invokeInt(new Object[] {vm, 1, count});
		if (count.getValue() != 1) return -1;
		return NativeLibrary.getInstance(libraries.resolve(System.mapLibraryName("instrument")).toString())
				.getFunction("Agent_OnAttach").invokeInt(new Object[] {vm.getValue(), agent.toAbsolutePath().toString(), null});
	}

	private static Path writeAgent(Path folder) throws IOException {
		Path agent = folder.resolve("boost-agent.jar");
		String entry = BoostAgent.class.getName().replace('.', '/') + ".class";
		Manifest manifest = new Manifest();
		Attributes attributes = manifest.getMainAttributes();
		attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
		attributes.putValue("Agent-Class", BoostAgent.class.getName());
		attributes.putValue("Can-Redefine-Classes", "true");
		attributes.putValue("Can-Retransform-Classes", "true");
		Files.createDirectories(folder);
		try (InputStream code = Boost.class.getClassLoader().getResourceAsStream(entry);
				OutputStream file = Files.newOutputStream(agent);
				JarOutputStream jar = new JarOutputStream(file, manifest)) {
			if (code == null) throw new IOException(entry + " is missing");
			jar.putNextEntry(new JarEntry(entry));
			code.transferTo(jar);
			jar.closeEntry();
		}
		return agent;
	}

	/** @return the classes with these internal names that the game has loaded */
	static synchronized Map<String, Class<?>> loaded(Set<String> names) {
		Map<String, Class<?>> loaded = new HashMap<>();
		for (Class<?> type : instrumentation.getAllLoadedClasses()) {
			if (type.getClassLoader() == Boost.class.getClassLoader() && names.contains(type.getName().replace('.', '/'))) loaded.put(type.getName().replace('.', '/'), type);
		}
		return loaded;
	}

	/** @return internal names of the loaded classes of the game whose code names one of these types */
	static synchronized Set<String> mentioning(Set<String> types) {
		Set<String> found = new HashSet<>();
		for (Class<?> type : instrumentation.getAllLoadedClasses()) {
			if (type.getClassLoader() != Boost.class.getClassLoader() || type.isArray() || type.isHidden()) continue;
			String name = type.getName().replace('.', '/');
			try {
				if (!Collections.disjoint(Mentions.in(new ClassReader(Members.code(name))).types(), types)) found.add(name);
			} catch (NotLiveException madeWhileRunning) {
				// it has no file, and nothing that was in the game from the start names it
			}
		}
		return found;
	}

	/** @return all loaded classes that build on this one */
	static synchronized List<Class<?>> childrenOf(Class<?> parent) {
		return Stream.<Class<?>>of(instrumentation.getAllLoadedClasses()).filter(type -> type != parent && parent.isAssignableFrom(type)).toList();
	}

	static synchronized Class<?>[] all() {
		return instrumentation.getAllLoadedClasses();
	}

	/** Lets LiveMods use what Java keeps to itself, in the package of this class. */
	static synchronized void open(Class<?> type) {
		instrumentation.redefineModule(type.getModule(), Set.of(), Map.of(), Map.of(type.getPackageName(), Set.of(Boost.class.getModule())), Set.of(), Map.of());
	}

	/** Java forgets what it has compiled of these classes. */
	static synchronized void again(Collection<Class<?>> types) throws UnmodifiableClassException {
		if (!types.isEmpty()) instrumentation.retransformClasses(types.toArray(Class<?>[]::new));
	}

	/** The code these classes run with right now, all mixins included. */
	static synchronized Map<Class<?>, byte[]> codeOf(Collection<Class<?>> types) throws UnmodifiableClassException {
		Map<Class<?>, byte[]> code = new ConcurrentHashMap<>();
		ClassFileTransformer reader = new ClassFileTransformer() {
			@Override
			public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
				if (type != null && types.contains(type)) code.put(type, type.isRecord() ? Records.countAgain(bytes) : bytes);
				return null;
			}
		};
		Set<Class<?>> missing = new HashSet<>(types);
		instrumentation.addTransformer(reader, true);
		try {
			while (!missing.isEmpty()) {
				try {
					instrumentation.retransformClasses(missing.toArray(Class<?>[]::new));
					break;
				} catch (ClassFormatError e) { // a record that Java has miscounted, but its code is here by now
					if (!missing.removeAll(code.keySet())) throw e;
				}
			}
		} finally {
			instrumentation.removeTransformer(reader);
		}
		return new HashMap<>(code);
	}

	/** All of them or none. */
	static synchronized void replace(Map<Class<?>, byte[]> code) throws UnmodifiableClassException, ClassNotFoundException {
		try {
			instrumentation.redefineClasses(code.entrySet().stream()
					.map(entry -> new ClassDefinition(entry.getKey(), entry.getValue())).toArray(ClassDefinition[]::new));
		} catch (ClassFormatError e) {
			throw explain(code.values(), e);
		}
	}

	/** Java only says what is wrong with a class when it loads one, so it gets each of them again where nobody uses them. */
	private static ClassFormatError explain(Collection<byte[]> code, ClassFormatError unclear) {
		for (byte[] each : code) {
			try {
				new ClassLoader(Boost.class.getClassLoader()) {
					void load() {
						defineClass(null, each, 0, each.length);
					}
				}.load();
			} catch (ClassFormatError e) {
				return e;
			} catch (LinkageError e) {
				// so it can be read
			}
		}
		return unclear;
	}
}
