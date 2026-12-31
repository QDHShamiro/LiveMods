package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.GsonBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.library.Installer.Report;
import dev.qdhshamiro.livemods.engine.library.Installer;
import dev.qdhshamiro.livemods.engine.library.JarInfo;
//? if >=1.21.2
import dev.qdhshamiro.livemods.part.WorldRegistries;

/**
 * Adds the mods in the folder {@code late} one after the other while a world is open, like a player. {@link JoinCheck} looks
 * whether a mod fits into the game, this one whether it also starts and the game goes on with it. A mod that runs already
 * in another version is replaced by the one in {@code late}.
 */
final class WorldJoin {
	/**
	 * @param problem why it needs a restart, null if it joined
	 * @param crash   what ended the game, null if it goes on
	 * @param over    whether this game says nothing about other mods any more
	 * @param waits   hooks that only work from the next start on
	 * @param notes   errors since it joined
	 */
	private record Result(String problem, String crash, boolean over, List<String> waits, List<String> notes) {
	}

	private static final int TICKS = 20;
	private static final Duration RETURN = Duration.ofSeconds(30);
	/** Even many textures are there after a part of it. */
	private static final Duration STILL = Duration.ofSeconds(90);
	private static final int DEEP = 12;
	/** Out of sight of the player. */
	private static final int HIGH = 20;
	/** What {@link dev.qdhshamiro.livemods.engine.board.SafetyNet} says about a mod it had to turn off. */
	private static final String CAUGHT = "made an error and went off again";
	/** Fabric's words for a mod that is not in the game. */
	private static final String MISSING = "which is missing";

	private final ClientGameTestContext context;
	private final LogWatch log;
	private final Path report;
	private final Map<String, Result> results = new LinkedHashMap<>();
	/** Errors that were there before. A mod that complains all the time does not count for the ones after it. */
	private final Set<String> said = new HashSet<>();
	/** The jar that is on its way into the game, and since when. */
	private volatile String current;
	private volatile long since;

	WorldJoin(ClientGameTestContext context, LogWatch log, Path report) {
		this.context = context;
		this.log = log;
		this.report = report;
	}

	void run() throws IOException {
		if (!LiveMods.settings().boost()) AddingChecks.command(context, "livemods boost on");
		List<Path> waiting = new ArrayList<>();
		try (Stream<Path> jars = Files.list(AddingChecks.GAME.resolve("late"))) {
			jars.sorted().forEach(waiting::add);
		}
		Thread watch = new Thread(this::watch, "LiveMods test watch");
		watch.setDaemon(true);
		watch.start();
		Map<String, Result> refused = new LinkedHashMap<>();
		// a mod that needs another one gets its turn again once more of them are in
		for (int before = -1; before != waiting.size();) {
			before = waiting.size();
			for (Path jar : List.copyOf(waiting)) {
				String name = jar.getFileName().toString();
				// stays like this if the game does not survive it
				write(name, new Result(null, "the game ended when it was added", false, List.of(), List.of()));
				since = System.nanoTime();
				current = name;
				Result result = join(jar);
				current = null;
				remove(name);
				if (result.over()) {
					write(name, result);
					System.out.flush();
					Runtime.getRuntime().halt(0); // the test cannot leave a world where nobody is
				}
				if (result.problem() == null) {
					waiting.remove(jar);
					refused.remove(name);
					write(name, result);
				} else {
					refused.put(name, result);
					if (!result.problem().contains(MISSING)) waiting.remove(jar);
				}
			}
		}
		refused.forEach(this::put);
		write();
	}

	/** Ends a game that stands still and says where, because the test waits for the game and so nobody else could. */
	private void watch() {
		try {
			while (true) {
				Thread.sleep(1000);
				String jar = current;
				if (jar == null || System.nanoTime() - since < STILL.toNanos()) continue;
				String where = "";
				for (Map.Entry<Thread, StackTraceElement[]> thread : Thread.getAllStackTraces().entrySet()) {
					if (thread.getValue().length == 0) continue;
					System.out.println("\n\"" + thread.getKey().getName() + "\" " + thread.getKey().getState());
					for (StackTraceElement line : thread.getValue()) System.out.println("\tat " + line);
					if (thread.getKey().getName().equals("Render thread")) where = Stream.of(thread.getValue()).limit(DEEP).map(StackTraceElement::toString).collect(Collectors.joining(" < "));
				}
				write(jar, new Result(null, "the game stood still at " + where, false, List.of(), List.of()));
				System.out.flush();
				Runtime.getRuntime().halt(1);
			}
		} catch (InterruptedException | IOException e) {
			e.printStackTrace();
		}
	}

	private Result join(Path late) throws IOException {
		unseen(log.take());
		Path jar = AddingChecks.MODS.resolve(late.getFileName());
		Files.copy(late, jar, StandardCopyOption.REPLACE_EXISTING);
		String problem;
		List<String> waits = new ArrayList<>();
		List<String> notes = new ArrayList<>();
		try {
			Report added = AddingChecks.join(context, jar);
			problem = added.later();
			if (added.outcome() != null) {
				notes.addAll(added.outcome().problems());
				for (String mod : added.outcome().change().on()) waits.addAll(LateMods.skipped(mod));
			}
		} catch (CompletionException e) {
			problem = Installer.reason(e);
		}
		if (problem != null) {
			Files.deleteIfExists(jar);
			return new Result(problem, null, false, waits, notes);
		}
		AddingChecks.await(context, "the loading screen", () -> context.computeOnClient(client -> client.getOverlay() == null));
		context.waitTicks(TICKS);
		// new content sends the player through the start of the connection again, and on a slow computer that takes a while
		long end = System.nanoTime() + RETURN.toNanos();
		AddingChecks.await(context, "the player", () -> System.nanoTime() > end || context.computeOnClient(client -> client.level != null || client.getSingleplayerServer() == null));
		boolean left = context.computeOnClient(client -> client.level == null);
		boolean over = left || !ToggleTest.isDrawn(context);
		if (over) notes.add(left ? "the player is not in the world any more" : "nothing is drawn any more");
		else save(notes);
		JarInfo wanted = JarInfo.read(late);
		String runs = FabricLoader.getInstance().getModContainer(wanted.id()).map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("none");
		if (!runs.equals(asFabric(wanted.version()))) notes.add("the game has version " + runs + " and not " + wanted.version());
		notes.addAll(unseen(log.take()));
		String error = notes.stream().filter(note -> note.contains(CAUGHT)).findFirst().orElse(null);
		return new Result(error, null, over, waits, notes.stream().distinct().toList());
	}

	/** A mod that breaks the saving would cost a player the world, and the game only says it in the log. */
	private void save(List<String> notes) {
		MinecraftServer server = context.computeOnClient(Minecraft::getSingleplayerServer);
		if (server == null) return;
		//? if >=1.21.2
		if (WorldRegistries.lacksOne(server)) notes.add("the world does not have all lists of data packs");
		CompletableFuture<Boolean> saved = server.submit(() -> {
			// only chunks with something new are saved, and the new block has to come from one that was there before the mod
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			BlockPos above = player.blockPosition().above(HIGH);
			BlockState there = server.overworld().getBlockState(above);
			BlockState leaves = there.is(Blocks.OAK_LEAVES) ? there : Blocks.OAK_LEAVES.defaultBlockState();
			server.overworld().setBlockAndUpdate(above, leaves.cycle(BlockStateProperties.PERSISTENT));
			return server.saveEverything(true, true, true);
		});
		AddingChecks.await(context, "the saved world", saved::isDone);
		if (saved.isCompletedExceptionally()) notes.add("the world cannot be saved: " + saved.handle((done, problem) -> problem).join());
	}

	/** The ones that nobody has seen before in this game. */
	private List<String> unseen(List<String> errors) {
		return errors.stream().filter(error -> said.add(error.replaceAll("0x[0-9a-f]+|@[0-9a-f]{4,}|\\d+", "#"))).toList();
	}

	/** Fabric writes some versions in another way, 1.04 becomes 1.4. */
	private static String asFabric(String version) {
		try {
			return Version.parse(version).getFriendlyString();
		} catch (VersionParsingException e) {
			return version;
		}
	}

	private synchronized void put(String jar, Result result) {
		results.put(jar, result);
	}

	private synchronized void remove(String jar) {
		results.remove(jar);
	}

	private synchronized void write(String jar, Result result) throws IOException {
		results.put(jar, result);
		write();
	}

	/** After each one, so that something is left if one of them ends the game. */
	private synchronized void write() throws IOException {
		Files.writeString(report, new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(results));
	}
}
