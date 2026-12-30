package dev.qdhshamiro.livemods.engine.profile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Finds the profiles other launchers keep on this computer. Only looks at the names of files. */
public final class Launchers {
	/** Folders with one profile in each folder, below the places where programs keep their files. */
	private static final List<String> MANY = List.of("ModrinthApp/profiles", "com.modrinth.theseus/profiles", "PrismLauncher/instances", "MultiMC/instances", "ATLauncher/instances",
			"gdlauncher_next/instances", "curseforge/minecraft/Instances", "Documents/curseforge/minecraft/Instances");
	private static final List<String> GAMES = List.of("", ".minecraft", "minecraft");

	/** @param mods its folder with the jars */
	public record Found(String name, Path mods, int count) {
	}

	private Launchers() {
	}

	/** @param game folder of the running game, which is left out. The profiles beside it belong to the same launcher */
	public static List<Found> find(Path game) {
		Path home = Path.of(System.getProperty("user.home"));
		List<Path> places = new ArrayList<>(List.of(home, home.resolve("AppData/Roaming"), home.resolve("Library/Application Support"), home.resolve(".local/share")));
		if (System.getenv("APPDATA") != null) places.add(Path.of(System.getenv("APPDATA")));
		return find(game, places);
	}

	static List<Found> find(Path game, List<Path> places) {
		Path here = game.toAbsolutePath().normalize();
		Map<Path, Found> found = new LinkedHashMap<>();
		Path beside = here.getParent();
		for (int i = 0; i < 2 && beside != null && beside.getFileName() != null; i++) { // Prism has the game one folder deeper
			String name = beside.getFileName().toString().toLowerCase(Locale.ROOT);
			if (name.equals("profiles") || name.equals("instances")) addAll(beside, here, found);
			beside = beside.getParent();
		}
		for (Path place : places) {
			for (String many : MANY) addAll(place.resolve(many), here, found);
			add("Minecraft Launcher", place.resolve(".minecraft"), here, found);
			add("Minecraft Launcher", place.resolve("minecraft"), here, found);
		}
		return found.values().stream().sorted(Comparator.comparing(one -> one.name().toLowerCase(Locale.ROOT))).toList();
	}

	private static void addAll(Path folder, Path here, Map<Path, Found> found) {
		if (!Files.isDirectory(folder)) return;
		try (Stream<Path> profiles = Files.list(folder)) {
			for (Path profile : profiles.toList()) {
				for (String game : GAMES) add(profile.getFileName().toString(), profile.resolve(game), here, found);
			}
		} catch (IOException e) {
			// somebody else's folder, there is just nothing to offer
		}
	}

	private static void add(String name, Path game, Path here, Map<Path, Found> found) {
		Path mods = game.resolve("mods").toAbsolutePath().normalize();
		if (mods.equals(here.resolve("mods")) || found.containsKey(mods) || !Files.isDirectory(mods)) return;
		try (Stream<Path> jars = Files.list(mods)) {
			int count = (int) jars.filter(jar -> jar.toString().endsWith(".jar")).count();
			if (count > 0) found.put(mods, new Found(name, mods, count));
		} catch (IOException e) {
			// as above
		}
	}
}
