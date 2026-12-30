package dev.qdhshamiro.livemods.engine.menu;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import dev.qdhshamiro.livemods.engine.library.JarInfo;
import dev.qdhshamiro.livemods.engine.library.Library.Item;
import dev.qdhshamiro.livemods.engine.library.Library.Place;
import dev.qdhshamiro.livemods.engine.menu.Desk.Mod;
import dev.qdhshamiro.livemods.engine.menu.Desk.State;
import dev.qdhshamiro.livemods.engine.menu.Desk.Tone;
import dev.qdhshamiro.livemods.engine.source.Kind;
import dev.qdhshamiro.livemods.engine.source.Project;
import dev.qdhshamiro.livemods.engine.source.Release;

/**
 * Pictures of the menu with real mods, to look at. Runs with {@code -Dlivemods.preview=<folder for the pictures>} and
 * {@code -Dlivemods.mods=<folder with jars>}. The jars are only read.
 */
@EnabledIfSystemProperty(named = "livemods.preview", matches = ".+")
class MenuPreview {
	@TempDir(cleanup = CleanupMode.NEVER)
	Path temp;
	private final Path out = Path.of(System.getProperty("livemods.preview", "."));

	private void save(Stage stage, String name, float mouseX, float mouseY) throws IOException, InterruptedException {
		stage.settle(mouseX, mouseY);
		ImageIO.write(stage.last.image, "png", out.resolve(name + ".png").toFile());
	}

	private static List<Mod> mods() throws IOException {
		List<Path> jars;
		try (Stream<Path> files = Files.list(Path.of(System.getProperty("livemods.mods")))) {
			jars = files.filter(file -> file.toString().endsWith(".jar")).sorted().toList();
		}
		List<Mod> mods = new ArrayList<>();
		for (Path jar : jars) {
			JarInfo about = JarInfo.read(jar);
			int i = mods.size();
			State state = about.id().contains("fabric") ? State.ALWAYS : i % 11 == 3 ? State.OFF : i % 13 == 5 ? State.RESTART : i % 29 == 7 ? State.PARTLY : i == 2 ? State.NEW : i % 31 == 9 ? State.LATER : State.LIVE;
			Release update = i % 9 != 4 ? null : new Release("Modrinth", "x", Kind.MOD, "9.4.1", Release.Channel.RELEASE, java.time.Instant.EPOCH, "x.jar", null, null, 0, java.util.Map.of(), List.of());
			boolean on = state != State.OFF && state != State.PARTLY && state != State.NEW;
			mods.add(new Mod(new Item(about, Place.WAITING, jar, i % 5 == 0 ? List.of("Cloth Config", "Some Library") : List.of(), null), state, on, state == State.RESTART || state == State.PARTLY ? 3 : 0, List.of(), update));
		}
		return mods;
	}

	private void projects(Stage stage) throws IOException {
		Path file = out.resolve("search.json");
		if (!Files.exists(file)) return;
		try (Reader in = Files.newBufferedReader(file)) {
			for (JsonElement hit : JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("hits")) {
				JsonObject one = hit.getAsJsonObject();
				stage.projects.add(new Project("Modrinth", one.get("slug").getAsString(), Kind.MOD, one.get("title").getAsString(), one.get("description").getAsString(), one.get("author").getAsString(),
						one.get("downloads").getAsLong(), null, URI.create("https://modrinth.com/mod/" + one.get("slug").getAsString())));
			}
		}
	}

	@Test
	void pictures() throws IOException, InterruptedException {
		int[][] sizes = {{1920, 1080, 2}, {2560, 1440, 3}, {854, 480, 2}};
		for (int[] size : sizes) {
			Stage stage = new Stage(temp.resolve(size[0] + ""));
			stage.width = size[0];
			stage.height = size[1];
			stage.scale = size[2];
			String at = "-" + size[0];
			projects(stage);
			List<Mod> mods = mods();
			stage.desk.show(mods);
			save(stage, "mods" + at, 480, 180);
			stage.menu.show(new ModDetails(stage.menu, mods.get(5)));
			save(stage, "details" + at, -1, -1);
			stage.menu.close();
			stage.desk.show(mods.stream().filter(mod -> mod.state() == State.LIVE).toList());
			stage.desk.save("PvP");
			stage.desk.save("Building");
			stage.desk.setServer(stage.desk.profiles().get(0), "mc.example.net", true);
			tab(stage, 1);
			save(stage, "browse" + at, 480, 200);
			stage.menu.show(new ProjectDetails(stage.menu, stage.projects.get(3)));
			save(stage, "project" + at, -1, -1);
			stage.menu.close();
			stage.packs.add(new Game.Pack(Kind.RESOURCE_PACK, "a", "Vanilla Tweaks", "Small changes that feel like vanilla", true, null));
			stage.packs.add(new Game.Pack(Kind.RESOURCE_PACK, "b", "Low Fire", "", false, null));
			tab(stage, 2);
			save(stage, "packs" + at, -1, -1);
			tab(stage, 3);
			save(stage, "profiles" + at, -1, -1);
			stage.menu.show(new ProfileDetails(stage.menu, stage.desk.profiles().get(0).name()));
			save(stage, "profile" + at, -1, -1);
			stage.menu.show(new LauncherDialog(stage.menu));
			save(stage, "launchers" + at, -1, -1);
			stage.menu.close();
			tab(stage, 4);
			stage.desk.say("Sodium runs after a restart. Its pre-launch code cannot run any more.", Tone.WARNING, "Restart now", () -> { });
			stage.desk.say("Freelook is running", Tone.GOOD);
			save(stage, "settings" + at, -1, -1);
		}
	}

	/** Pages are chosen with the mouse, like a player would. */
	private static void tab(Stage stage, int index) {
		stage.frame(-1, -1);
		float width = Math.min(660, stage.last.width() - 20);
		float height = Math.min(410, stage.last.height() - 20);
		boolean wide = width >= 460;
		stage.click((stage.last.width() - width) / 2 + 15, (stage.last.height() - height) / 2 + (wide ? 34 : 8) + index * 22 + 10);
	}
}
