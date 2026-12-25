package dev.qdhshamiro.livemods.engine.source;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.qdhshamiro.livemods.engine.source.Release.Channel;

class DownloadsTest {
	private static final byte[] CONTENT = "abc".getBytes(StandardCharsets.UTF_8);
	private static final String SHA_1 = "a9993e364706816aba3e25717850c26c9cd0d89d";
	private static final String SHA_256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

	private final Downloads downloads = new Downloads(new Web("Test", Map.of(), false));
	private FakeInternet internet;
	@TempDir
	Path folder;

	@BeforeEach
	void connect() throws IOException {
		internet = new FakeInternet();
		internet.put("m.jar", 200, CONTENT, Map.of());
	}

	@AfterEach
	void disconnect() {
		internet.close();
	}

	private static Release release(URI address, long size, Map<String, String> hashes) {
		return new Release("Test", "p", Kind.MOD, "1", Channel.RELEASE, Instant.EPOCH, "m.jar", address, null, size, hashes, List.of());
	}

	private String refuse(Release release) throws IOException {
		String message = assertThrows(IOException.class, () -> downloads.get(release, folder)).getMessage();
		try (Stream<Path> files = Files.list(folder)) {
			assertEquals(List.of(), files.toList());
		}
		return message;
	}

	@Test
	void getsAFile() throws IOException {
		internet.put("start", 302, new byte[0], Map.of("Location", "/m.jar"));
		Path file = downloads.get(release(internet.address("start"), 3, Map.of("SHA-1", "wrong, but there is a better one", "SHA-256", SHA_256.toUpperCase())), folder);
		assertEquals(folder.resolve("m.jar"), file);
		assertArrayEquals(CONTENT, Files.readAllBytes(file));
		downloads.get(release(internet.address("m.jar"), 0, Map.of("SHA-1", SHA_1)), folder);
		downloads.get(release(internet.address("m.jar"), 0, Map.of()), folder);
		try (Stream<Path> files = Files.list(folder)) {
			assertEquals(List.of(file), files.toList());
		}
	}

	@Test
	void refusesEverythingElse() throws IOException {
		assertEquals("m.jar is not the file Test promised", refuse(release(internet.address("m.jar"), 3, Map.of("SHA-1", SHA_256))));
		assertEquals("Test sent more than expected", refuse(release(internet.address("m.jar"), 2, Map.of())));
		assertEquals("m.jar is not complete", refuse(release(internet.address("m.jar"), 4, Map.of())));
		assertEquals("m.jar can only be downloaded on its page", refuse(release(null, 3, Map.of())));
		assertEquals("Test does not know this", refuse(release(internet.address("other.jar"), 3, Map.of())));
		internet.put("circle", 302, new byte[0], Map.of("Location", "/circle"));
		assertEquals("Test leads in circles", refuse(release(internet.address("circle"), 3, Map.of())));
	}

	@Test
	void wantsAnEncryptedConnection() {
		Downloads real = new Downloads();
		assertTrue(assertThrows(IOException.class, () -> real.get(release(internet.address("m.jar"), 3, Map.of()), folder)).getMessage().contains("not encrypted"));
		assertTrue(assertThrows(IOException.class, () -> real.get(release(folder.toUri(), 3, Map.of()), folder)).getMessage().contains("not encrypted"));
		assertEquals(List.of(), internet.questions);
	}

	@Test
	void canBeCancelled() throws IOException {
		Thread.currentThread().interrupt();
		assertThrows(InterruptedIOException.class, () -> downloads.get(release(internet.address("m.jar"), 3, Map.of()), folder));
		assertFalse(Thread.interrupted());
		assertFalse(Files.exists(folder.resolve("m.jar")));
	}

	@ParameterizedTest
	@CsvSource({
			"good-1.0+2.jar, good-1.0+2.jar",
			"../../evil.jar, evil.jar",
			"'C:\\Windows\\evil.exe', evil.exe.jar",
			"'a:b?.JAR', a_b_.jar",
			"CON.jar, mod-CON.jar",
			"nul.x.jar, mod-nul.x.jar",
			"'..', mod-.jar",
			"'.jar', jar.jar",
			"'a. .jar', a.jar",
	})
	void makesNamesSafe(String name, String safe) {
		assertEquals(safe, Downloads.safeName(name, Kind.MOD));
	}
}
