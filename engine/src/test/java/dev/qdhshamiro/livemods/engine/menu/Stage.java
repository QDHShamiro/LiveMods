package dev.qdhshamiro.livemods.engine.menu;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;

import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.engine.library.Installer;
import dev.qdhshamiro.livemods.engine.library.Library;
import dev.qdhshamiro.livemods.engine.menu.Input.Key;
import dev.qdhshamiro.livemods.engine.profile.Profiles;
import dev.qdhshamiro.livemods.engine.settings.Settings;
import dev.qdhshamiro.livemods.engine.source.Kind;
import dev.qdhshamiro.livemods.engine.source.Project;
import dev.qdhshamiro.livemods.engine.source.Release;
import dev.qdhshamiro.livemods.engine.source.Release.Channel;
import dev.qdhshamiro.livemods.engine.source.Release.Need;
import dev.qdhshamiro.livemods.engine.source.Search;
import dev.qdhshamiro.livemods.engine.source.Source;

/** A menu without a game around it. Everything in the background happens at once. */
final class Stage implements Game, Source {
	final List<String> calls = new ArrayList<>();
	final List<Pack> packs = new ArrayList<>();
	final List<Project> projects = new ArrayList<>();
	final Settings settings;
	final Changes changes;
	final Desk desk;
	final Menu menu;
	String clipboard = "";
	String server;
	boolean shaders;
	/** Whether the game does things only after the frame, like the real one. */
	boolean waits;
	final List<Runnable> waiting = new ArrayList<>();
	int width = 1920;
	int height = 1080;
	int scale = 2;
	ImageCanvas last;
	private final Path folder;

	Stage(Path folder) throws IOException {
		this.folder = folder.toAbsolutePath().normalize();
		Files.createDirectories(this.folder.resolve("mods"));
		settings = new Settings(this.folder.resolve("livemods"));
		changes = new Changes(this.folder);
		Library library = new Library(this.folder);
		Installer installer = new Installer(this.folder, version(), library, changes, (release, into) -> {
			throw new IOException("No downloads in a test");
		}, Runnable::run, Runnable::run, settings::boost);
		desk = new Desk(this, settings, library, changes, installer, new Profiles(this.folder), key -> List.of(this));
		menu = new Menu(desk);
		menu.opened();
	}

	/** One frame with the mouse somewhere, in units. */
	boolean frame(float mouseX, float mouseY) {
		last = new ImageCanvas(width, height, scale);
		boolean stays = menu.frame(last, mouseX, mouseY);
		last.end();
		return stays;
	}

	/** Until nothing moves any more. */
	void settle(float mouseX, float mouseY) throws InterruptedException {
		for (int i = 0; i < 12; i++) {
			Thread.sleep(35);
			frame(mouseX, mouseY);
		}
	}

	/** A click on the first place with this text. */
	void click(String text) {
		frame(-1, -1);
		ImageCanvas.Text place = last.texts.stream().filter(one -> one.text().equals(text)).findFirst()
				.orElseThrow(() -> new AssertionError("There is no " + text + " in " + last.texts.stream().map(ImageCanvas.Text::text).toList()));
		click(place.x() + 1, place.y() - 2);
	}

	void click(float x, float y) {
		menu.input().press(x, y, 0);
		frame(x, y);
		menu.input().release(0);
		frame(x, y);
	}

	void type(String text) {
		menu.input().type(text);
		frame(-1, -1);
	}

	boolean key(Key key) {
		menu.input().key(key, false, false);
		return frame(-1, -1);
	}

	boolean shows(String text) {
		frame(-1, -1);
		return last.texts.stream().anyMatch(one -> one.text().contains(text));
	}

	@Override
	public Path folder() {
		return folder;
	}

	@Override
	public String version() {
		return "1.21.11";
	}

	@Override
	public Executor main() {
		return task -> {
			if (waits) waiting.add(task);
			else task.run();
		};
	}

	@Override
	public Executor background() {
		return Runnable::run;
	}

	@Override
	public void browse(URI page) {
		calls.add("browse " + page);
	}

	@Override
	public void open(Path folder) {
		calls.add("open " + this.folder.relativize(folder));
	}

	@Override
	public String clipboard() {
		return clipboard;
	}

	@Override
	public String server() {
		return server;
	}

	@Override
	public void tell(String text) {
		calls.add("tell " + text);
	}

	@Override
	public void restart() {
		calls.add("restart");
	}

	@Override
	public List<Pack> packs(Kind kind) {
		return packs.stream().filter(pack -> pack.kind() == kind).toList();
	}

	@Override
	public boolean hasShaders() {
		return shaders;
	}

	@Override
	public void turn(Pack pack, boolean on) {
		calls.add(pack.name() + (on ? " on" : " off"));
		packs.replaceAll(one -> one == pack ? new Pack(one.kind(), one.id(), one.name(), one.summary(), on, one.file()) : one);
	}

	@Override
	public String name() {
		return "Modrinth";
	}

	@Override
	public Project.Page search(Search search) {
		calls.add("search " + search.words() + " " + search.kind() + " " + search.skip());
		List<Project> found = projects.stream().filter(project -> project.name().toLowerCase().contains(search.words().toLowerCase())).toList();
		return new Project.Page(found.stream().skip(search.skip()).limit(Search.PAGE).toList(), found.size());
	}

	@Override
	public Optional<Project> open(String link) {
		calls.add("link " + link);
		return projects.stream().filter(project -> link.endsWith(project.id())).findFirst();
	}

	@Override
	public List<Release> releases(Project project, String game) {
		List<Release> releases = new ArrayList<>();
		for (int i = 9; i > 0; i--) {
			releases.add(new Release(name(), project.id(), project.kind(), "1." + i + ".0+mc1.21.11", i == 9 ? Channel.BETA : Channel.RELEASE, Instant.parse("2026-1" + i % 3 + "-0" + i + "T12:00:00Z"),
					project.id() + "-1." + i + ".jar", null, project.page(), 0, Map.of(), List.of()));
		}
		return releases;
	}

	@Override
	public Optional<Release> release(Need need, String game) {
		return Optional.empty();
	}
}
