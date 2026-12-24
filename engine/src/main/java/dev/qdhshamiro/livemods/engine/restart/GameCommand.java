package dev.qdhshamiro.livemods.engine.restart;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The command that starts this game again, without the launcher. Contains the login of the player, so never print it. */
public final class GameCommand {
	private static final String MAIN = "net.fabricmc.loader.impl.launch.knot.KnotClient";
	private static final String MAC_WINDOW = "-XstartOnFirstThread";
	private static final Set<String> QUICK_PLAY = Set.of("--quickPlayMultiplayer", "--quickPlaySingleplayer", "--quickPlayRealms", "--server", "--port");

	private GameCommand() {
	}

	/** Where the player is, to bring them back there. */
	public record Place(String option, String value) {
		public static final Place MENU = new Place(null, null);

		public static Place server(String address) {
			return new Place("--quickPlayMultiplayer", address);
		}

		public static Place world(String folder) {
			return new Place("--quickPlaySingleplayer", folder);
		}
	}

	/** @param gameArguments what {@code FabricLoader.getLaunchArguments(false)} returns */
	public static List<String> ofThisGame(String[] gameArguments, Place place) {
		String java = ProcessHandle.current().info().command()
				.orElseGet(() -> System.getProperty("java.home") + "/bin/java");
		return of(java, ManagementFactory.getRuntimeMXBean().getInputArguments(), System.getProperty("java.class.path"), List.of(gameArguments), place,
				System.getProperty("os.name").startsWith("Mac"));
	}

	static List<String> of(String java, List<String> jvmArguments, String classPath, List<String> gameArguments, Place place, boolean mac) {
		List<String> command = new ArrayList<>();
		command.add(java);
		for (String argument : jvmArguments) {
			if (!belongsToLauncher(argument)) command.add(argument);
		}
		// the launcher of Java keeps this one for itself, and without it there is no window on a Mac
		if (mac && !command.contains(MAC_WINDOW)) command.add(MAC_WINDOW);
		command.add("-cp");
		command.add(classPath);
		command.add(MAIN);
		for (int i = 0; i < gameArguments.size(); i++) {
			String argument = gameArguments.get(i);
			if (QUICK_PLAY.contains(argument)) {
				i++;
			} else if (argument.equals("--versionType") && i + 1 < gameArguments.size()) {
				String type = beforeFabric(gameArguments.get(++i));
				if (!type.isEmpty()) command.addAll(List.of(argument, type));
			} else if (QUICK_PLAY.stream().noneMatch(option -> argument.startsWith(option + "="))) {
				command.add(argument);
			}
		}
		if (place.option() != null) {
			command.add(place.option());
			command.add(place.value());
		}
		return command;
	}

	/** Fabric adds its name at every start. Without this the title screen says Fabric/Fabric after a restart. */
	private static String beforeFabric(String versionType) {
		if (versionType.equals("Fabric")) return "";
		return versionType.endsWith("/Fabric") ? versionType.substring(0, versionType.length() - "/Fabric".length()) : versionType;
	}

	/** The Modrinth App talks to the game it started itself. The next one does not have to wait for that. */
	private static boolean belongsToLauncher(String argument) {
		if (argument.startsWith("-Djava.class.path=") || argument.startsWith("-Dsun.java.command=")) return true;
		if (argument.startsWith("-Dmodrinth.internal.ipc.")) return true;
		return argument.startsWith("-javaagent:") && argument.replace('\\', '/').matches(".*/theseus-[^/]*\\.jar(=.*)?");
	}
}
