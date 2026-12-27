package dev.qdhshamiro.livemods.engine.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.qdhshamiro.livemods.engine.source.Release.Channel;
import dev.qdhshamiro.livemods.engine.source.Release.Need;

/** The answers are shortened copies of real ones. */
class SourcesTest {
	private static final String GAME = "1.21.11";

	private FakeInternet internet;
	private Modrinth modrinth;
	private CurseForge curseForge;
	private GitHub gitHub;

	@BeforeEach
	void connect() throws IOException {
		internet = new FakeInternet();
		modrinth = new Modrinth(internet.address("v2/"), new Web("Modrinth", Map.of(), false));
		curseForge = new CurseForge(internet.address("v1/"), new Web("CurseForge", Map.of("x-api-key", "secret"), false));
		gitHub = new GitHub(internet.address(""), new Web("GitHub", Map.of(), false));
	}

	@AfterEach
	void disconnect() {
		internet.close();
	}

	private static String version(String project, String number, String type, String day, String dependencies) {
		return "{'id': 'v-" + project + "', 'project_id': '" + project + "', 'version_number': '" + number + "', 'version_type': '" + type + "', 'date_published': '2026-11-" + day + "T23:50:29.935866Z',"
				+ "'files': [{'hashes': {'sha1': 'a1', 'sha512': 'a5'}, 'url': 'https://cdn/x-sources.jar', 'filename': 'x-sources.jar', 'primary': false, 'size': 1},"
				+ "{'hashes': {'sha1': 'b1', 'sha512': 'b5'}, 'url': 'https://cdn/" + project + " [1].jar', 'filename': '" + project + "-" + number + ".jar', 'primary': true, 'size': 2015248}],"
				+ "'dependencies': [" + dependencies + "]}";
	}

	private static String need(String project, String version, String type) {
		return "{'version_id': " + (version == null ? "null" : "'" + version + "'") + ", 'project_id': " + (project == null ? "null" : "'" + project + "'") + ", 'dependency_type': '" + type + "'}";
	}

	private static Project mod(String id) {
		return new Project("", id, Kind.MOD, id, "", "", 0, null, URI.create("https://page/" + id));
	}

	@Test
	void searchesModrinth() throws IOException {
		internet.json("v2/search", "{'hits': [{'project_id': 'bEpr0Arc', 'slug': 'litematica', 'author': 'masa', 'title': 'Litematica', 'description': 'Schematics',"
				+ "'downloads': 29903561, 'icon_url': 'https://cdn/i.png'}, {'project_id': 'x', 'slug': 'x', 'author': 'y', 'title': 'X', 'description': '', 'downloads': 0, 'icon_url': ''}], 'total_hits': 42}");
		Project.Page page = modrinth.search(new Search(" lite & matica ", Kind.MOD, GAME, 20));
		assertEquals(42, page.total());
		assertEquals(new Project("Modrinth", "bEpr0Arc", Kind.MOD, "Litematica", "Schematics", "masa", 29903561, URI.create("https://cdn/i.png"), URI.create("https://modrinth.com/mod/litematica")),
				page.projects().get(0));
		assertNull(page.projects().get(1).icon());
		assertTrue(internet.last().address().getRawQuery().contains("query=lite%20%26%20matica"));
		assertEquals("[[\"project_type:mod\"],[\"categories:fabric\"],[\"versions:1.21.11\"],[\"client_side!=unsupported\"]]", internet.last().value("facets").replace("\\u003d", "="));
		assertEquals("20", internet.last().value("offset"));
	}

	@Test
	void looksForAProjectWithTheNameOfAMod() throws IOException {
		internet.json("v2/project/some-lib/version", "[" + version("some-lib", "1.0", "release", "01", "") + "]");
		assertEquals("some-lib", modrinth.named("some_lib", GAME).orElseThrow().project());
		assertEquals(Optional.empty(), modrinth.named("nothing", GAME));
	}

	@Test
	void findsReleasesOnModrinth() throws IOException {
		internet.json("v2/project/P/version", "[" + version("P", "1.0", "release", "01", "") + "," + version("P", "2.0", "beta", "03", "") + ","
				+ version("P", "1.1", "release", "02", need("A", null, "required") + "," + need("B", null, "optional") + "," + need(null, null, "required") + "," + need("C", null, "embedded")) + "]");
		List<Release> releases = modrinth.releases(mod("P"), GAME);
		assertEquals(List.of("2.0", "1.1", "1.0"), releases.stream().map(Release::version).toList());
		assertEquals("[\"fabric\"]", internet.last().value("loaders"));
		assertEquals("[\"1.21.11\"]", internet.last().value("game_versions"));
		assertEquals(new Release("Modrinth", "P", Kind.MOD, "1.1", Channel.RELEASE, Instant.parse("2026-11-02T23:50:29.935866Z"), "P-1.1.jar", URI.create("https://cdn/P%20%5B1%5D.jar"),
				URI.create("https://modrinth.com/mod/P"), 2015248, Map.of("SHA-1", "b1", "SHA-512", "b5"), List.of(new Need("A", null))), Release.best(releases).orElseThrow());
	}

	@Test
	void knowsFilesByTheirHash() throws IOException {
		internet.json("v2/version_files", "{'b1': " + version("P", "1.0", "release", "01", "") + "}");
		assertEquals("P", modrinth.identify(List.of("b1", "00", "b1")).get("b1").project());
		assertEquals("{\"hashes\":[\"b1\",\"00\"],\"algorithm\":\"sha1\"}", internet.last().body());
		assertEquals(Map.of(), modrinth.identify(List.of()));
	}

	@Test
	void findsUpdates() throws IOException {
		internet.json("v2/version_files", "{'old': " + version("P", "1.0", "release", "01", "") + ", 'same': " + version("Q", "1.0", "release", "05", "") + "}");
		internet.json("v2/version_files/update", "{'old': " + version("P", "1.1", "release", "02", "") + ", 'same': " + version("Q", "1.0", "release", "05", "") + "}");
		Map<String, Release> updates = modrinth.updates(List.of("old", "same", "unknown"), GAME);
		assertEquals(Set.of("old"), updates.keySet());
		assertEquals("1.1", updates.get("old").version());
		assertEquals(2, internet.questions.size());
		assertTrue(internet.last().body().contains("\"version_types\":[\"release\"]"), internet.last().body());
		assertTrue(internet.last().body().contains("\"game_versions\":[\"1.21.11\"]"), internet.last().body());
		internet.json("v2/version_files", "{'old': " + version("P", "1.0", "beta", "01", "") + "}");
		modrinth.updates(List.of("old"), GAME);
		assertTrue(internet.last().body().contains("\"version_types\":[\"release\",\"beta\"]"), internet.last().body());
	}

	@ParameterizedTest
	@CsvSource({
			"https://modrinth.com/mod/litematica, litematica",
			"modrinth.com/mod/litematica/version/0.26.17?x=y, litematica",
			"https://modrinth.com/project/bEpr0Arc#top, bEpr0Arc",
	})
	void opensLinksToModrinth(String link, String project) throws IOException {
		internet.json("v2/project/" + project, "{'id': 'bEpr0Arc', 'slug': 'litematica', 'title': 'Litematica', 'description': 'd', 'downloads': 5, 'icon_url': null, 'project_type': 'mod'}");
		assertEquals("bEpr0Arc", modrinth.open(link).orElseThrow().id());
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "litematica", "https://modrinth.com/user/masa", "https://evil.example/modrinth.com/mod/x", "https://github.com/maruohon", "https://github.com.evil.example/a/b"})
	void ignoresOtherLinks(String link) throws IOException {
		assertTrue(modrinth.open(link).isEmpty());
		assertTrue(curseForge.open(link).isEmpty());
		assertTrue(gitHub.open(link).isEmpty());
		assertEquals(List.of(), internet.questions);
	}

	@Test
	void bringsWhatAModNeeds() throws IOException {
		internet.json("v2/project/A/version", "[" + version("A", "1", "release", "01", need("P", null, "required") + "," + need("THERE", null, "required") + "," + need(null, "v-C", "required")) + "]");
		internet.json("v2/version/v-C", version("C", "1", "release", "01", need("A", null, "required") + "," + need("GONE", null, "required")));
		internet.json("v2/project/OLD/version", "[]");
		Release wanted = new Release("Modrinth", "P", Kind.MOD, "1", Channel.RELEASE, Instant.EPOCH, "p.jar", null, null, 0, Map.of(),
				List.of(new Need("A", null), new Need("OLD", null), new Need(null, "v-C"), new Need("A", "v-other")));
		Basket basket = Basket.fill(modrinth, wanted, Set.of("THERE"), GAME);
		assertEquals(List.of("P", "A", "C"), basket.releases().stream().map(Release::project).toList());
		assertEquals(List.of("OLD", "GONE"), basket.missing());
	}

	private static final String CURSE_MOD = "{'id': 308892, 'name': 'Litematica', 'slug': 'litematica', 'summary': 's', 'downloadCount': 7, 'classId': 6, 'links': {'websiteUrl': 'https://www.curseforge.com/minecraft/mc-mods/litematica'},"
			+ "'authors': [{'name': 'masady'}], 'logo': {'thumbnailUrl': 'https://media/i.png'}}";

	@Test
	void searchesCurseForge() throws IOException {
		internet.json("v1/mods/search", "{'data': [" + CURSE_MOD + "], 'pagination': {'index': 0, 'pageSize': 20, 'resultCount': 1, 'totalCount': 1}}");
		Project found = curseForge.search(new Search("lite", Kind.MOD, GAME, 0)).projects().get(0);
		assertEquals(new Project("CurseForge", "308892", Kind.MOD, "Litematica", "s", "masady", 7, URI.create("https://media/i.png"), URI.create("https://www.curseforge.com/minecraft/mc-mods/litematica")), found);
		assertEquals("secret", internet.last().key());
		assertEquals(List.of("432", "6", "4", GAME, "lite"), List.of(internet.last().value("gameId"), internet.last().value("classId"), internet.last().value("modLoaderType"),
				internet.last().value("gameVersion"), internet.last().value("searchFilter")));
		assertEquals(found, curseForge.open("https://www.curseforge.com/minecraft/mc-mods/litematica/files/1").orElseThrow());
		assertEquals("litematica", internet.last().value("slug"));
	}

	@Test
	void findsReleasesOnCurseForge() throws IOException {
		String more = ", 'modId': 308892, 'displayName': 'L 1', 'fileName': 'l-1.jar', 'fileDate': '2026-01-01T00:00:00.123Z', 'fileLength': 9, 'hashes': [{'value': 'b1', 'algo': 1}, {'value': 'b0', 'algo': 2}],"
				+ "'dependencies': [{'modId': 5, 'relationType': 3}, {'modId': 6, 'relationType': 2}]";
		internet.json("v1/mods/308892", "{'data': " + CURSE_MOD + "}");
		internet.json("v1/mods/308892/files", "{'data': [{'id': 1, 'isAvailable': true, 'releaseType': 1, 'downloadUrl': null" + more + "}, {'id': 2, 'isAvailable': false, 'releaseType': 1" + more
				+ "}, {'id': 3, 'isAvailable': true, 'isServerPack': true, 'releaseType': 1" + more + "}]}");
		assertEquals(new Release("CurseForge", "308892", Kind.MOD, "L 1", Channel.RELEASE, Instant.parse("2026-01-01T00:00:00.123Z"), "l-1.jar", null,
				URI.create("https://www.curseforge.com/minecraft/mc-mods/litematica/files/1"), 9, Map.of("SHA-1", "b1", "MD5", "b0"), List.of(new Need("5", null))),
				curseForge.release(new Need("308892", null), GAME).orElseThrow());
	}

	@Test
	void showsTheKeyToNobodyElse() throws IOException {
		internet.put("v1/mods/7", 302, new byte[0], Map.of("Location", internet.address("elsewhere").toString()));
		assertThrows(NotFoundException.class, () -> curseForge.release(new Need("7", null), GAME));
		assertEquals("/elsewhere", internet.last().address().getPath());
		assertNull(internet.last().key());
	}

	@Test
	void saysThatThereIsNoInternet() {
		internet.close();
		assertEquals("Modrinth is out of reach, are you online?", assertThrows(IOException.class, () -> modrinth.search(new Search("", Kind.MOD, GAME, 0))).getMessage());
	}

	@Test
	void saysWhatIsWrong() {
		internet.put("v1/mods/search", 403, new byte[0], Map.of());
		assertEquals("CurseForge does not accept the key", assertThrows(IOException.class, () -> curseForge.search(new Search("", Kind.MOD, GAME, 0))).getMessage());
		internet.put("v2/search", 429, new byte[0], Map.of());
		assertEquals("Modrinth was asked too often, try again later", assertThrows(IOException.class, () -> modrinth.search(new Search("", Kind.MOD, GAME, 0))).getMessage());
		internet.put("repos/a/b", 403, new byte[0], Map.of("X-RateLimit-Remaining", "0"));
		assertEquals("GitHub was asked too often, try again later", assertThrows(IOException.class, () -> gitHub.open("github.com/a/b")).getMessage());
		internet.put("v2/search", 502, new byte[0], Map.of());
		assertEquals("Modrinth has a problem, it answered 502", assertThrows(IOException.class, () -> modrinth.search(new Search("", Kind.MOD, GAME, 0))).getMessage());
		internet.json("v2/search", "<html>");
		assertEquals("Modrinth gave an answer that makes no sense", assertThrows(IOException.class, () -> modrinth.search(new Search("", Kind.MOD, GAME, 0))).getMessage());
	}

	private static String asset(String name) {
		return "{'name': '" + name + "', 'size': 3, 'digest': 'sha256:ab', 'download_count': 1, 'browser_download_url': 'https://github.com/d/" + name + "'}";
	}

	@Test
	void picksTheRightJarOnGitHub() throws IOException {
		internet.json("repos/FabricMC/fabric", "{'full_name': 'FabricMC/fabric-api', 'name': 'fabric-api', 'description': null, 'owner': {'login': 'FabricMC', 'avatar_url': 'https://a/1'}, 'html_url': 'https://github.com/FabricMC/fabric-api'}");
		internet.json("repos/FabricMC/fabric-api/releases", "[{'tag_name': 'v3', 'draft': true, 'prerelease': false, 'published_at': null, 'html_url': 'https://h/3', 'assets': []},"
				+ "{'tag_name': 'v2', 'draft': false, 'prerelease': true, 'published_at': '2026-12-22T14:27:21Z', 'html_url': 'https://h/2', 'assets': [" + asset("m-1.21.1.jar") + "," + asset("notes.txt") + "]},"
				+ "{'tag_name': 'v1', 'draft': false, 'prerelease': false, 'published_at': '2026-12-21T14:27:21Z', 'html_url': 'https://h/1', 'assets': [" + String.join(",", asset("m-neoforge-1.21.11.jar"),
				asset("m-1.21.11-sources.jar"), asset("m-1.21.11.jar")) + "]}]");
		Project project = gitHub.open("https://github.com/FabricMC/fabric.git").orElseThrow();
		assertEquals("FabricMC/fabric-api", project.id());
		List<Release> releases = gitHub.releases(project, GAME);
		assertEquals(List.of("m-1.21.11.jar", "m-neoforge-1.21.11.jar", "m-1.21.1.jar"), releases.stream().map(Release::file).toList());
		assertEquals(Map.of("SHA-256", "ab"), releases.get(0).hashes());
		assertEquals(Channel.BETA, releases.get(2).channel());
	}

	@Test
	void repairsAddresses() throws IOException {
		assertEquals("https://x/a%20%5B1%5D%2B%25%C3%A4.jar?b=c", Web.address(" https://x/a [1]%2B%\u00e4.jar?b=c ").toString());
		assertThrows(IOException.class, () -> Web.address("https://"));
	}
}
