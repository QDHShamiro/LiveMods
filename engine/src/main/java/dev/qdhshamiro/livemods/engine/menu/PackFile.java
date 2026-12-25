package dev.qdhshamiro.livemods.engine.menu;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import dev.qdhshamiro.livemods.engine.source.Kind;

/** A resource pack or shader in the folder where the game looks for it. */
record PackFile(Kind kind, Path file) {
	static String folder(Kind kind) {
		return kind == Kind.SHADER ? "shaderpacks" : "resourcepacks";
	}

	/** Takes a copy of a pack from anywhere. */
	static PackFile copy(Path file, Path game) throws IOException {
		Kind kind = kindOf(file);
		Path folder = Files.createDirectories(game.toAbsolutePath().normalize().resolve(folder(kind)));
		Path copy = folder.resolve(file.getFileName());
		try {
			if (!file.toAbsolutePath().normalize().equals(copy)) Files.copy(file, copy);
		} catch (FileAlreadyExistsException e) {
			throw new IOException("There is another " + file.getFileName() + " already", e);
		}
		return new PackFile(kind, copy);
	}

	private static Kind kindOf(Path file) throws IOException {
		if (!file.toString().endsWith(".zip")) throw new IOException(file.getFileName() + " is not a mod, resource pack or shader");
		try (ZipFile zip = new ZipFile(file.toFile())) {
			if (zip.getEntry("pack.mcmeta") != null) return Kind.RESOURCE_PACK;
			if (zip.stream().anyMatch(entry -> entry.getName().startsWith("shaders/"))) return Kind.SHADER;
		} catch (ZipException e) {
			throw new IOException(file.getFileName() + " is damaged", e);
		}
		throw new IOException(file.getFileName() + " is not a resource pack or shader");
	}
}
