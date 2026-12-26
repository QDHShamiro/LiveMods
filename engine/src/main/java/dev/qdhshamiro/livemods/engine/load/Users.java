package dev.qdhshamiro.livemods.engine.load;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;

import net.fabricmc.loader.api.ModContainer;

/** Finds code that knows the classes of another mod by name. It would go on using them, also when a new copy comes. */
final class Users {
	private static final String CLASS = ".class";
	private static final int TEXT = 1;
	private static final int TYPE = 7;
	private static final int STRING = 8;
	private static final int MEMBER = 12;

	private Users() {
	}

	/** @return internal names of the classes in the jar of this mod, without those of jars inside */
	static Set<String> classes(ModContainer mod) throws IOException {
		Set<String> names = new HashSet<>();
		for (Path root : mod.getRootPaths()) {
			try (Stream<Path> files = Files.walk(root)) {
				for (Path file : files.filter(file -> file.toString().endsWith(CLASS)).toList()) {
					String name = root.relativize(file).toString().replace('\\', '/');
					if (!name.startsWith("META-INF/") && !name.endsWith("-info" + CLASS)) names.add(name.substring(0, name.length() - CLASS.length()));
				}
			}
		}
		return names;
	}

	static boolean uses(ModContainer mod, Set<String> names) throws IOException {
		for (Path root : mod.getRootPaths()) {
			try (Stream<Path> files = Files.walk(root)) {
				for (Path file : files.filter(file -> file.toString().endsWith(CLASS)).toList()) {
					if (names(Files.readAllBytes(file), names)) return true;
				}
			}
		}
		return false;
	}

	/** Whether the code calls one of these classes, or has its name in a string. */
	private static boolean names(byte[] code, Set<String> names) {
		ClassReader reader;
		try {
			reader = new ClassReader(code);
		} catch (IllegalArgumentException notForThisJava) {
			return false;
		}
		char[] buffer = new char[reader.getMaxStringLength()];
		for (int i = TEXT; i < reader.getItemCount(); i++) {
			int item = reader.getItem(i);
			if (item == 0) continue;
			int tag = reader.readByte(item - 1);
			if (tag == TYPE && names.contains(reader.readUTF8(item, buffer))) return true;
			if (tag == STRING && names.contains(reader.readUTF8(item, buffer).replace('.', '/'))) return true;
			if (tag == MEMBER && mentions(reader.readUTF8(item + 2, buffer), names)) return true;
		}
		return false;
	}

	private static boolean mentions(String descriptor, Set<String> names) {
		for (int start = descriptor.indexOf('L'); start >= 0; start = descriptor.indexOf('L', start + 1)) {
			int end = descriptor.indexOf(';', start);
			if (end > 0 && names.contains(descriptor.substring(start + 1, end))) return true;
		}
		return false;
	}
}
