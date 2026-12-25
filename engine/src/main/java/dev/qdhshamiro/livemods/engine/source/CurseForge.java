package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.qdhshamiro.livemods.engine.source.Release.Channel;
import dev.qdhshamiro.livemods.engine.source.Release.Need;

/** curseforge.com. Works only with a key of the player's own, because CurseForge does not allow to share one. */
public final class CurseForge implements Source {
	private static final URI API = URI.create("https://api.curseforge.com/v1/");
	private static final Pattern LINK = Pattern.compile("(?:https?://)?(?:www\\.)?curseforge\\.com/minecraft/(mc-mods|texture-packs|shaders)/([\\w-]+).*");
	private static final Map<String, Kind> KINDS = Map.of("mc-mods", Kind.MOD, "texture-packs", Kind.RESOURCE_PACK, "shaders", Kind.SHADER);
	private static final int MINECRAFT = 432;
	private static final int FABRIC = 4;
	private static final int BY_POPULARITY = 2;
	private static final int NEEDED = 3;
	private static final int SHA_1 = 1;
	private static final int MD_5 = 2;

	private record Mods(List<Mod> data, Pagination pagination) {
	}

	private record Pagination(long totalCount) {
	}

	private record OneMod(Mod data) {
	}

	private record Mod(long id, String name, String slug, String summary, long downloadCount, int classId, Links links, List<Author> authors, Logo logo) {
	}

	private record Links(String websiteUrl) {
	}

	private record Author(String name) {
	}

	private record Logo(String thumbnailUrl) {
	}

	private record Files(List<File> data) {
	}

	private record File(long id, long modId, boolean isAvailable, String displayName, String fileName, int releaseType, String fileDate, long fileLength, String downloadUrl,
			List<Hash> hashes, List<Dependency> dependencies, boolean isServerPack) {
	}

	private record Hash(String value, int algo) {
	}

	private record Dependency(long modId, int relationType) {
	}

	private final URI api;
	private final Web web;

	/** @param key of the player, from console.curseforge.com. Only CurseForge itself gets to see it */
	public CurseForge(String key) {
		this(API, new Web("CurseForge", Map.of("x-api-key", key.strip())));
	}

	CurseForge(URI api, Web web) {
		this.api = api;
		this.web = web;
	}

	/** What a player without a key can do instead: look for it in the browser and drop the file into the game. */
	public static URI inBrowser(Search search) {
		return Web.with(URI.create("https://www.curseforge.com/minecraft/search"),
				Map.of("search", search.words().strip(), "version", search.game(), "class", KINDS.entrySet().stream().filter(kind -> kind.getValue() == search.kind()).findFirst().orElseThrow().getKey()));
	}

	@Override
	public String name() {
		return "CurseForge";
	}

	@Override
	public Project.Page search(Search search) throws IOException {
		Map<String, Object> question = question(search.kind(), search.game());
		question.putAll(Map.of("searchFilter", search.words().strip(), "index", search.skip(), "pageSize", Search.PAGE, "sortField", BY_POPULARITY, "sortOrder", "desc",
				"gameId", MINECRAFT, "classId", search.kind().curseForge));
		Mods found = web.get(Web.with(api.resolve("mods/search"), question), Mods.class);
		List<Project> projects = new ArrayList<>();
		for (Mod mod : found.data()) projects.add(project(mod, search.kind()));
		return new Project.Page(projects, found.pagination() == null ? projects.size() : found.pagination().totalCount());
	}

	private static Map<String, Object> question(Kind kind, String game) {
		Map<String, Object> question = new HashMap<>(Map.of("gameVersion", game));
		if (kind == Kind.MOD) question.put("modLoaderType", FABRIC);
		return question;
	}

	private Project project(Mod mod, Kind kind) throws IOException {
		String author = mod.authors() == null || mod.authors().isEmpty() ? "" : mod.authors().get(0).name();
		URI icon = mod.logo() == null || mod.logo().thumbnailUrl() == null || mod.logo().thumbnailUrl().isEmpty() ? null : Web.address(mod.logo().thumbnailUrl());
		return new Project(name(), Long.toString(mod.id()), kind, mod.name(), mod.summary(), author, mod.downloadCount(), icon, Web.address(mod.links().websiteUrl()));
	}

	@Override
	public Optional<Project> open(String link) throws IOException {
		Matcher parts = LINK.matcher(link.strip());
		if (!parts.matches()) return Optional.empty();
		Kind kind = KINDS.get(parts.group(1));
		Mods found = web.get(Web.with(api.resolve("mods/search"), Map.of("gameId", MINECRAFT, "classId", kind.curseForge, "slug", parts.group(2))), Mods.class);
		return found.data().isEmpty() ? Optional.empty() : Optional.of(project(found.data().get(0), kind));
	}

	@Override
	public List<Release> releases(Project project, String game) throws IOException {
		return releases(project.id(), project.kind(), project.page(), game);
	}

	private List<Release> releases(String project, Kind kind, URI page, String game) throws IOException {
		List<Release> releases = new ArrayList<>();
		for (File file : web.get(Web.with(api.resolve("mods/" + Web.encode(project) + "/files"), question(kind, game)), Files.class).data()) {
			if (file.isAvailable() && !file.isServerPack()) releases.add(release(file, kind, page));
		}
		releases.sort(Release.NEWEST_FIRST);
		return releases;
	}

	@Override
	public Optional<Release> release(Need need, String game) throws IOException {
		Mod mod = web.get(api.resolve("mods/" + Web.encode(need.project())), OneMod.class).data();
		return Release.best(releases(need.project(), Kind.MOD, Web.address(mod.links().websiteUrl()), game));
	}

	private Release release(File file, Kind kind, URI page) throws IOException {
		Map<String, String> hashes = new LinkedHashMap<>();
		for (Hash hash : file.hashes()) {
			if (hash.algo() == SHA_1) hashes.put("SHA-1", hash.value());
			if (hash.algo() == MD_5) hashes.put("MD5", hash.value());
		}
		List<Need> needs = file.dependencies().stream().filter(each -> each.relationType() == NEEDED).map(each -> new Need(Long.toString(each.modId()), null)).toList();
		Channel channel = file.releaseType() == 1 ? Channel.RELEASE : file.releaseType() == 2 ? Channel.BETA : Channel.ALPHA;
		URI download = file.downloadUrl() == null || file.downloadUrl().isEmpty() ? null : Web.address(file.downloadUrl());
		return new Release(name(), Long.toString(file.modId()), kind, file.displayName(), channel, Instant.parse(file.fileDate()), Downloads.safeName(file.fileName(), kind),
				download, Web.address(page + "/files/" + file.id()), file.fileLength(), hashes, needs);
	}
}
