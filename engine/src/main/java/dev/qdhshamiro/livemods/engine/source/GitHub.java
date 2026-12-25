package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.annotations.SerializedName;

import dev.qdhshamiro.livemods.engine.source.Release.Channel;
import dev.qdhshamiro.livemods.engine.source.Release.Need;

/** Jars in the releases of a repository. GitHub does not know about Minecraft, so their names have to tell what fits. */
public final class GitHub implements Source {
	private static final URI API = URI.create("https://api.github.com/");
	private static final Pattern LINK = Pattern.compile("(?:https?://)?(?:www\\.)?github\\.com/([\\w-]+)/([\\w.-]+?)(?:\\.git)?(?:[/?#].*)?");
	private static final Pattern NO_MOD = Pattern.compile(".*[-_.](sources?|dev|javadoc|api|slim|shadow|all-dev)\\.jar");
	private static final Pattern OTHER_LOADER = Pattern.compile(".*(forge|quilt|paper|spigot|bukkit|velocity).*");
	private static final int LAST_RELEASES = 20;

	private record Repository(@SerializedName("full_name") String fullName, String name, String description, Owner owner, @SerializedName("html_url") String page) {
	}

	private record Owner(String login, @SerializedName("avatar_url") String avatar) {
	}

	private record Tag(@SerializedName("tag_name") String name, boolean draft, boolean prerelease, @SerializedName("published_at") String date, @SerializedName("html_url") String page, List<Asset> assets) {
	}

	private record Asset(String name, long size, String digest, @SerializedName("download_count") long downloads, @SerializedName("browser_download_url") String url) {
	}

	private final URI api;
	private final Web web;

	public GitHub() {
		this(API, new Web("GitHub", Map.of()));
	}

	GitHub(URI api, Web web) {
		this.api = api;
		this.web = web;
	}

	@Override
	public String name() {
		return "GitHub";
	}

	/** Finds nothing, GitHub needs a link. */
	@Override
	public Project.Page search(Search search) {
		return Project.Page.EMPTY;
	}

	@Override
	public Optional<Project> open(String link) throws IOException {
		Matcher parts = LINK.matcher(link.strip());
		if (!parts.matches()) return Optional.empty();
		Repository found = web.get(api.resolve("repos/" + parts.group(1) + "/" + parts.group(2)), Repository.class);
		return Optional.of(new Project(name(), found.fullName(), Kind.MOD, found.name(), found.description() == null ? "" : found.description(), found.owner().login(), 0,
				Web.address(found.owner().avatar()), Web.address(found.page())));
	}

	/** All jars that could be the mod. Those that name this version of Minecraft and no other loader come first. */
	@Override
	public List<Release> releases(Project project, String game) throws IOException {
		List<Release> releases = new ArrayList<>();
		for (Tag tag : web.get(Web.with(api.resolve("repos/" + project.id() + "/releases"), Map.of("per_page", LAST_RELEASES)), Tag[].class)) {
			if (tag.draft()) continue;
			for (Asset asset : tag.assets()) {
				String name = asset.name().toLowerCase(Locale.ROOT);
				if (name.endsWith(Kind.MOD.ending) && !NO_MOD.matcher(name).matches()) releases.add(release(project, tag, asset));
			}
		}
		Pattern version = Pattern.compile("(?<![\\d.])" + Pattern.quote(game) + "(?!\\.?\\d)");
		releases.sort(Comparator.comparing((Release release) -> !version.matcher(release.file()).find() && !version.matcher(release.version()).find())
				.thenComparing(release -> OTHER_LOADER.matcher(release.file().toLowerCase(Locale.ROOT)).matches())
				.thenComparing(Release.NEWEST_FIRST));
		return releases;
	}

	private Release release(Project project, Tag tag, Asset asset) throws IOException {
		Map<String, String> hashes = asset.digest() != null && asset.digest().startsWith("sha256:") ? Map.of("SHA-256", asset.digest().substring("sha256:".length())) : Map.of();
		return new Release(name(), project.id(), Kind.MOD, tag.name(), tag.prerelease() ? Channel.BETA : Channel.RELEASE, Instant.parse(tag.date()),
				Downloads.safeName(asset.name(), Kind.MOD), Web.address(asset.url()), Web.address(tag.page()), asset.size(), hashes, List.of());
	}

	/** Repositories do not say what they need. */
	@Override
	public Optional<Release> release(Need need, String game) {
		return Optional.empty();
	}
}
