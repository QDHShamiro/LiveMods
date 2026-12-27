package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.annotations.SerializedName;

import dev.qdhshamiro.livemods.engine.source.Release.Channel;
import dev.qdhshamiro.livemods.engine.source.Release.Need;
import dev.qdhshamiro.livemods.engine.util.Json;

/** modrinth.com, with the same interface its own app uses. Also tells which project a file belongs to. */
public final class Modrinth implements Source {
	private static final URI API = URI.create("https://api.modrinth.com/v2/");
	private static final Pattern LINK = Pattern.compile("(?:https?://)?(?:www\\.)?modrinth\\.com/(?:mod|plugin|datapack|project|resourcepack|shader)/([\\w!@$().+,'-]+).*");
	/** As many files as one question may be about. */
	private static final int MOST_HASHES = 500;
	/** Projects with another name than their mod. */
	private static final Map<String, String> OTHER_NAMES = Map.of("cloth-config2", "cloth-config", "yet_another_config_lib_v3", "yacl",
			"yet_another_config_lib", "yacl", "player_animation_library", "playeranimationlibrary", "fabric", "fabric-api");

	private record Hits(List<Hit> hits, @SerializedName("total_hits") long total) {
	}

	private record Hit(@SerializedName("project_id") String id, String slug, String author, String title, String description, long downloads, @SerializedName("icon_url") String icon) {
	}

	private record Known(String id, String slug, String title, String description, long downloads, @SerializedName("icon_url") String icon, @SerializedName("project_type") String type) {
	}

	private record Version(@SerializedName("project_id") String project, @SerializedName("version_number") String number, @SerializedName("version_type") String type,
			@SerializedName("date_published") String date, List<File> files, List<Dependency> dependencies, List<String> loaders) {
	}

	private record File(Map<String, String> hashes, String url, String filename, boolean primary, long size) {
	}

	private record Dependency(@SerializedName("version_id") String version, @SerializedName("project_id") String project, @SerializedName("dependency_type") String type) {
	}

	/** Versions by the hash of their file. */
	private static final class ByHash extends LinkedHashMap<String, Version> {
	}

	private final URI api;
	private final Web web;

	public Modrinth() {
		this(API, new Web("Modrinth", Map.of()));
	}

	Modrinth(URI api, Web web) {
		this.api = api;
		this.web = web;
	}

	@Override
	public String name() {
		return "Modrinth";
	}

	@Override
	public Project.Page search(Search search) throws IOException {
		String facets = json(List.of(List.of("project_type:" + search.kind().modrinth), List.of("categories:" + search.kind().loader), List.of("versions:" + search.game()),
				List.of("client_side!=unsupported")));
		boolean isEmpty = search.words().isBlank();
		Hits found = web.get(Web.with(api.resolve("search"), Map.of("query", search.words().strip(), "facets", facets, "index", isEmpty ? "downloads" : "relevance",
				"limit", Search.PAGE, "offset", search.skip())), Hits.class);
		List<Project> projects = new ArrayList<>();
		for (Hit hit : found.hits()) projects.add(project(hit.id(), hit.slug(), search.kind(), hit.title(), hit.description(), hit.author(), hit.downloads(), hit.icon()));
		return new Project.Page(projects, found.total());
	}

	private Project project(String id, String slug, Kind kind, String title, String description, String author, long downloads, String icon) throws IOException {
		return new Project(name(), id, kind, title, description, author, downloads, icon == null || icon.isEmpty() ? null : Web.address(icon), page(kind, slug));
	}

	private static URI page(Kind kind, String project) throws IOException {
		return Web.address("https://modrinth.com/" + kind.modrinth + "/" + project);
	}

	@Override
	public Optional<Project> open(String link) throws IOException {
		Matcher parts = LINK.matcher(link.strip());
		if (!parts.matches()) return Optional.empty();
		Known known = web.get(api.resolve("project/" + Web.encode(parts.group(1))), Known.class);
		Kind kind = Arrays.stream(Kind.values()).filter(each -> each.modrinth.equals(known.type())).findFirst().orElse(null);
		if (kind == null) return Optional.empty();
		return Optional.of(project(known.id(), known.slug(), kind, known.title(), known.description(), "", known.downloads(), known.icon()));
	}

	@Override
	public List<Release> releases(Project project, String game) throws IOException {
		return releases(project.id(), project.kind(), game);
	}

	private List<Release> releases(String project, Kind kind, String game) throws IOException {
		Version[] versions = web.get(Web.with(api.resolve("project/" + Web.encode(project) + "/version"),
				Map.of("loaders", json(List.of(kind.loader)), "game_versions", json(List.of(game)), "include_changelog", false)), Version[].class);
		List<Release> releases = new ArrayList<>();
		for (Version version : versions) release(version, kind).ifPresent(releases::add);
		releases.sort(Release.NEWEST_FIRST);
		return releases;
	}

	@Override
	public Optional<Release> named(String mod, String game) throws IOException {
		Set<String> names = new LinkedHashSet<>(List.of(OTHER_NAMES.getOrDefault(mod, mod), mod.replace('_', '-'), mod.replace("_", ""), mod.replace("-", "")));
		for (String name : names) {
			try {
				Optional<Release> found = Release.best(releases(name, Kind.MOD, game));
				if (found.isPresent()) return found;
			} catch (NotFoundException e) {
				// no project is called like that
			}
		}
		return Optional.empty();
	}

	@Override
	public Optional<Release> release(Need need, String game) throws IOException {
		if (need.release() == null) return Release.best(releases(need.project(), Kind.MOD, game));
		return release(web.get(api.resolve("version/" + Web.encode(need.release())), Version.class), Kind.MOD);
	}

	/** @return the releases these files are, for each SHA-1 Modrinth knows */
	public Map<String, Release> identify(Collection<String> hashes) throws IOException {
		return ask("version_files", hashes, Map.of());
	}

	/** @return newer releases of the same projects, for each SHA-1 that has one. Nobody who uses a finished version is offered a beta */
	public Map<String, Release> updates(Collection<String> hashes, String game) throws IOException {
		Map<String, Release> known = identify(hashes);
		Map<String, Release> updates = new LinkedHashMap<>();
		for (Channel channel : Channel.values()) {
			List<String> there = known.keySet().stream().filter(hash -> known.get(hash).channel() == channel).toList();
			List<String> types = Arrays.stream(Channel.values()).filter(each -> each.compareTo(channel) <= 0).map(each -> each.name().toLowerCase(Locale.ROOT)).toList();
			Map<String, ?> question = Map.of("loaders", List.of(Kind.MOD.loader), "game_versions", List.of(game), "version_types", types);
			ask("version_files/update", there, question).forEach((hash, release) -> {
				if (release.date().isAfter(known.get(hash).date())) updates.put(hash, release);
			});
		}
		return updates;
	}

	private Map<String, Release> ask(String what, Collection<String> hashes, Map<String, ?> more) throws IOException {
		List<String> all = hashes.stream().distinct().toList();
		Map<String, Release> known = new LinkedHashMap<>();
		for (int i = 0; i < all.size(); i += MOST_HASHES) {
			Map<String, Object> question = new LinkedHashMap<>(more);
			question.put("hashes", all.subList(i, Math.min(i + MOST_HASHES, all.size())));
			question.put("algorithm", "sha1");
			for (Map.Entry<String, Version> answer : web.post(api.resolve(what), question, ByHash.class).entrySet()) {
				if (!all.contains(answer.getKey())) continue;
				Optional<Release> release = release(answer.getValue(), Kind.MOD);
				if (release.isPresent()) known.put(answer.getKey(), release.get());
			}
		}
		return known;
	}

	private Optional<Release> release(Version version, Kind kind) throws IOException {
		File file = version.files().stream().filter(File::primary).findFirst().orElse(version.files().isEmpty() ? null : version.files().get(0));
		if (file == null) return Optional.empty();
		Map<String, String> hashes = new LinkedHashMap<>();
		file.hashes().forEach((algorithm, hash) -> hashes.put(algorithm.equals("sha512") ? "SHA-512" : "SHA-1", hash));
		List<Need> needs = version.dependencies().stream().filter(each -> each.type().equals("required") && (each.project() != null || each.version() != null))
				.map(each -> new Need(each.project(), each.version())).toList();
		Channel channel = switch (Objects.requireNonNullElse(version.type(), "")) {
			case "release" -> Channel.RELEASE;
			case "beta" -> Channel.BETA;
			default -> Channel.ALPHA;
		};
		return Optional.of(new Release(name(), version.project(), kind, version.number(), channel, Instant.parse(version.date()), Downloads.safeName(file.filename(), kind),
				Web.address(file.url()), page(kind, version.project()), file.size(), hashes, needs));
	}

	private static String json(Object value) {
		return Json.SHORT.toJson(value);
	}
}
