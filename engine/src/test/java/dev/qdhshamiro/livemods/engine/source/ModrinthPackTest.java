package dev.qdhshamiro.livemods.engine.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModrinthPackTest {
	private static final String FILE = "{\"path\":\"%s\",\"hashes\":{\"sha1\":\"1\",\"sha512\":\"2\"},\"downloads\":[\"%s\"],\"fileSize\":3%s}";
	private static final String CDN = "https://cdn.modrinth.com/data/x.jar";

	@TempDir
	Path temp;

	private Path pack(String loader, String files, Map<String, String> more) throws IOException {
		Path pack = temp.resolve("test.mrpack");
		Map<String, String> entries = new LinkedHashMap<>(more);
		entries.put("modrinth.index.json", "{\"name\":\"Test pack\",\"files\":[" + files + "],\"dependencies\":{\"minecraft\":\"1\",\"" + loader + "\":\"1\"}}");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(pack))) {
			for (Map.Entry<String, String> entry : entries.entrySet()) {
				out.putNextEntry(new ZipEntry(entry.getKey()));
				out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
			}
		}
		return pack;
	}

	private void unpack(Path pack) throws IOException {
		ModrinthPack.unpack(pack, temp.resolve("mods"), temp.resolve("game"), (release, folder) -> {
			assertEquals(Map.of("SHA-512", "2", "SHA-1", "1"), release.hashes());
			return Files.writeString(Files.createDirectories(folder).resolve(release.file()), "net");
		}, step -> { });
	}

	private List<String> files() throws IOException {
		try (Stream<Path> all = Files.walk(temp)) {
			return all.filter(Files::isRegularFile).map(file -> temp.relativize(file).toString().replace('\\', '/')).filter(file -> !file.endsWith(".mrpack")).sorted().toList();
		}
	}

	@Test
	void bringsModsPacksAndSettings() throws IOException {
		Files.writeString(Files.createDirectories(temp.resolve("game/config")).resolve("mine.json"), "mine");
		Path pack = pack("fabric-loader", String.join(",", FILE.formatted("mods/a.jar", CDN, ""), FILE.formatted("mods/server.jar", CDN, ",\"env\":{\"client\":\"unsupported\"}"),
				FILE.formatted("resourcepacks/r.zip", CDN, "")),
				Map.of("overrides/mods/b.jar", "b", "overrides/config/mine.json", "theirs", "overrides/config/deep/new.json", "new", "overrides/options.txt", "no", "overrides/config/../../../evil.txt", "no"));
		assertEquals("Test pack", ModrinthPack.name(pack));
		unpack(pack);
		assertEquals(List.of("game/config/deep/new.json", "game/config/mine.json", "game/resourcepacks/r.zip", "mods/a.jar", "mods/b.jar"), files());
		assertEquals("mine", Files.readString(temp.resolve("game/config/mine.json")));
	}

	@Test
	void takesNothingFromStrangePlaces() throws IOException {
		for (String address : List.of("https://example.net/a.jar", "https://cdn.modrinth.com.example.net/a.jar")) {
			Path pack = pack("fabric-loader", FILE.formatted("mods/a.jar", address, ""), Map.of());
			assertTrue(assertThrows(IOException.class, () -> unpack(pack)).getMessage().contains("may not use"));
		}
		assertFalse(Files.exists(temp.resolve("mods/a.jar")));
	}

	@Test
	void saysWhatIsWrong() throws IOException {
		Path forge = pack("neoforge", "", Map.of());
		assertTrue(assertThrows(IOException.class, () -> unpack(forge)).getMessage().contains("not for Fabric"));
		Path broken = Files.writeString(temp.resolve("broken.mrpack"), "x");
		assertTrue(assertThrows(IOException.class, () -> unpack(broken)).getMessage().contains("damaged"));
	}
}
