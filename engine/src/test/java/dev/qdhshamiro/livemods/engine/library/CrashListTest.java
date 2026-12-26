package dev.qdhshamiro.livemods.engine.library;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.qdhshamiro.livemods.engine.restart.Rescue;

class CrashListTest {
	private static final String SHIPPED = "{\"mods\": [{\"id\": \"tested\", \"versions\": [\"1\", \"2\"], \"reason\": \"It crashes the game when it joins\"}]}";

	@TempDir
	Path game;

	@Test
	void knowsTheModsOfOurTestsByIdAndVersion() throws IOException {
		CrashList list = new CrashList(game, SHIPPED);
		assertEquals(Optional.of("It crashes the game when it joins"), list.why(List.of(jar("tested", "2"))));
		assertEquals(Optional.empty(), list.why(List.of(jar("tested", "3"))));
		assertEquals(Optional.empty(), list.why(List.of(jar("other", "1"))));
		assertEquals(Optional.of("It crashes the game when it joins"), list.why(List.of(jar("other", "1"), jar("tested", "1"))));
	}

	@Test
	void remembersAJarThatCrashedHere() throws IOException {
		Path crashed = jar("mine", "1");
		new CrashList(game, "").add(List.of(new Rescue.Mod("mine", "1", "Mine", Rescue.hash(crashed))));
		CrashList next = new CrashList(game, "");
		assertEquals(Optional.of("It crashed the game before"), next.why(List.of(crashed)));
		assertEquals(Optional.empty(), next.why(List.of(jar("mine", "2"))), "another build may work");
	}

	@Test
	void theListThatComesWithLiveModsCanBeRead() throws IOException {
		assertEquals(Optional.empty(), new CrashList(game).why(List.of(jar("fine", "1"))));
	}

	private Path jar(String id, String version) throws IOException {
		Path jar = game.resolve(id + "-" + version + ".jar");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			out.putNextEntry(new ZipEntry("fabric.mod.json"));
			out.write(("{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"" + version + "\"}").getBytes());
		}
		return jar;
	}
}
