package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

import dev.qdhshamiro.livemods.engine.restart.GameCommand;
import dev.qdhshamiro.livemods.engine.restart.QuickRestart;

/**
 * With {@code -Dlivemods.restart=<file>} the game restarts itself once, without a window. The second one writes down
 * whether it was started like the first.
 */
public final class RestartCheck implements PreLaunchEntrypoint {
	private static final String SERVER = "server.invalid:25566";

	private record Report(boolean moved, boolean sameOptions, boolean sameMods, boolean sameArguments, boolean backOnServer) {
	}

	@Override
	public void onPreLaunch() {
		String file = System.getProperty("livemods.restart");
		if (file == null) return;
		int exit = 0;
		try {
			run(Path.of(file));
		} catch (IOException | RuntimeException e) {
			e.printStackTrace();
			exit = 1;
		}
		System.out.flush();
		Runtime.getRuntime().halt(exit);
	}

	private static void run(Path report) throws IOException {
		Path game = FabricLoader.getInstance().getGameDir();
		Path before = game.resolve("mods/new.jar.disabled");
		Path after = game.resolve("mods/new.txt");
		Path notes = game.resolve("restart-check.txt");
		List<String> options = ManagementFactory.getRuntimeMXBean().getInputArguments();
		String mods = FabricLoader.getInstance().getAllMods().stream().map(mod -> mod.getMetadata().getId()).sorted().toList().toString();
		List<String> arguments = List.of(FabricLoader.getInstance().getLaunchArguments(false));
		QuickRestart restart = new QuickRestart(game);
		if (!Files.exists(notes)) {
			Files.write(notes, List.of(options.toString(), mods, arguments.toString()));
			Files.writeString(before, "");
			restart.prepare(Map.of(before, after), GameCommand.ofThisGame(arguments.toArray(String[]::new), GameCommand.Place.server(SERVER)));
			return;
		}
		List<String> first = Files.readAllLines(notes);
		int own = arguments.indexOf("--quickPlayMultiplayer");
		boolean back = own >= 0 && arguments.get(own + 1).equals(SERVER);
		List<String> rest = new ArrayList<>(arguments);
		if (back) rest.subList(own, own + 2).clear();
		restart.ready();
		Files.writeString(report, new Gson().toJson(new Report(Files.exists(after) && !Files.exists(before), options.toString().equals(first.get(0)),
				mods.equals(first.get(1)), rest.toString().equals(first.get(2)), back)));
	}
}
