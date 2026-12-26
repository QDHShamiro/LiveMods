package dev.qdhshamiro.livemods.engine.restart;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.sun.management.OperatingSystemMXBean;

import dev.qdhshamiro.livemods.engine.library.JarInfo;
import dev.qdhshamiro.livemods.engine.restart.GameCommand.Place;

/**
 * The next game, which loads while this one still runs. It has the mods the player wants, waits until this one has ended,
 * and then takes its place. If it does not start, this one simply goes on.
 */
public final class SecondGame {
	public enum State {
		LOADING, READY, FAILED
	}

	private static final String READY = "beside-ready";
	private static final String PLACE = "beside-place.txt";
	private static final long GB = 1L << 30;
	/** What a game takes beside its heap: code, textures and the graphics driver. */
	private static final long OUTSIDE_HEAP = 3 * GB / 2;
	private static final int MOVE_SECONDS = 30;

	private final Path game;
	private final Map<Path, Path> moves;
	/** What the next game needs in its folder. This one does not use those files. */
	private final Map<Path, Path> early = new LinkedHashMap<>();
	/** Jars this game has locked. The next one is told to leave them out. */
	private final Map<Path, Path> late = new LinkedHashMap<>();
	private final List<Path> moved = new ArrayList<>();
	private Process process;

	private SecondGame(Path game, Map<Path, Path> moves) {
		this.game = game.toAbsolutePath().normalize();
		this.moves = Map.copyOf(moves);
	}

	/**
	 * @param moves   what has to be renamed for the changes of the player
	 * @param command see {@link GameCommand}
	 * @throws IOException if there can be no second game right now. Then nothing has changed
	 */
	public static SecondGame start(Path game, Map<Path, Path> moves, List<String> command) throws IOException {
		Runtime runtime = Runtime.getRuntime();
		if (!hasRoom(freeMemory(), runtime.totalMemory(), runtime.maxMemory())) throw new IOException("There is not enough free memory for two games");
		return start(ProcessHandle.current().pid(), game, moves, command);
	}

	static SecondGame start(long first, Path game, Map<Path, Path> moves, List<String> command) throws IOException {
		SecondGame second = new SecondGame(game, moves);
		List<String> all = GameCommand.beside(command, first, second.sort(moves));
		Path folder = Files.createDirectories(second.game.resolve("livemods"));
		Files.deleteIfExists(folder.resolve(READY));
		Files.deleteIfExists(folder.resolve(PLACE));
		try {
			for (Map.Entry<Path, Path> move : second.early.entrySet()) {
				Files.move(move.getKey(), move.getValue());
				second.moved.add(move.getKey());
			}
			second.process = new ProcessBuilder(all).directory(second.game.toFile())
					.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
		} catch (IOException e) {
			second.takeBack();
			throw e;
		}
		second.process.getOutputStream().close();
		return second;
	}

	/**
	 * The next game is started with the same limit and fills its heap about as far as this one has, at least as far as a
	 * game needs while it loads. This one may still grow into what it has not taken yet.
	 *
	 * @param free     memory of the computer that nobody uses
	 * @param heapNow  what this game has taken for its heap
	 * @param heapMost what it may take, {@code -Xmx}
	 */
	static boolean hasRoom(long free, long heapNow, long heapMost) {
		long next = Math.max(heapNow, Math.min(heapMost, OUTSIDE_HEAP));
		long growth = Math.min(heapMost - heapNow, GB);
		return free >= next + growth + OUTSIDE_HEAP;
	}

	private static long freeMemory() {
		// what Java calls free on Linux leaves out everything that only speeds up files
		try (Stream<String> lines = Files.lines(Path.of("/proc/meminfo"))) {
			return lines.filter(line -> line.startsWith("MemAvailable")).mapToLong(line -> Long.parseLong(line.replaceAll("\\D", "")) << 10).findFirst().orElse(0);
		} catch (IOException e) {
			return ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean system ? system.getFreeMemorySize() : 0;
		}
	}

	/** @return ids of the mods that have to stay out of the next game */
	private Set<String> sort(Map<Path, Path> moves) throws IOException {
		Set<String> on = new TreeSet<>();
		Set<String> off = new TreeSet<>();
		for (Map.Entry<Path, Path> move : moves.entrySet()) {
			if (!Files.exists(move.getKey())) continue;
			boolean comes = isMod(move.getValue());
			if (comes && Files.exists(move.getValue())) throw new IOException(move.getValue().getFileName() + " is still in use");
			if (comes || isMod(move.getKey())) (comes ? on : off).add(JarInfo.read(move.getKey()).id());
			(comes ? early : late).put(move.getKey(), move.getValue());
		}
		if (!Collections.disjoint(on, off)) throw new IOException("Another version of the same mod is still in use");
		return off;
	}

	private boolean isMod(Path file) {
		return file.toAbsolutePath().normalize().startsWith(game.resolve("mods")) && file.getFileName().toString().endsWith(".jar");
	}

	public long process() {
		return process.pid();
	}

	public State state() {
		if (!process.isAlive()) return State.FAILED;
		return Files.exists(game.resolve("livemods").resolve(READY)) ? State.READY : State.LOADING;
	}

	/** @return false if the player has changed something since it was started */
	public boolean isStillRight(Map<Path, Path> moves) {
		return this.moves.equals(moves);
	}

	/**
	 * Call this right before this game ends.
	 *
	 * @return what the {@link QuickRestart} still has to rename
	 */
	public Map<Path, Path> handOver(Place place) throws IOException {
		List<String> lines = new ArrayList<>(List.of(place.option() == null ? "" : place.option(), place.option() == null ? "" : place.value()));
		if (!late.isEmpty()) lines.add("moves");
		Files.write(game.resolve("livemods").resolve(PLACE), lines);
		return late;
	}

	/** Ends it, and everything is like before. */
	public void stop() {
		process.destroyForcibly();
		try {
			process.waitFor(10, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		takeBack();
	}

	private void takeBack() {
		for (Path from : moved) {
			try {
				Files.move(early.get(from), from);
			} catch (IOException e) {
				// then the mod is on after the next start, which is what the player wanted
			}
		}
		moved.clear();
	}

	/** Whether this game was started next to another one. */
	public static boolean isSecond() {
		return first() != null;
	}

	private static Long first() {
		return Long.getLong(GameCommand.BESIDE);
	}

	/**
	 * Says that this game is ready and returns when the other one has ended.
	 *
	 * @return where the player was
	 */
	public static Place waitForTurn(Path game) throws IOException, InterruptedException {
		Path folder = Files.createDirectories(game.resolve("livemods"));
		Files.write(folder.resolve(READY), new byte[0]);
		ProcessHandle.of(first()).ifPresent(process -> process.onExit().join());
		Files.deleteIfExists(folder.resolve(READY));
		Path file = folder.resolve(PLACE);
		if (!Files.exists(file)) return Place.MENU;
		List<String> lines = Files.readAllLines(file);
		Files.delete(file);
		if (lines.size() > 2) {
			for (int i = 0; i < MOVE_SECONDS * 10 && !Files.exists(folder.resolve(QuickRestart.RESULT)); i++) Thread.sleep(100);
			Thread.sleep(100); // it may still be writing
		}
		return lines.get(0).isEmpty() ? Place.MENU : new Place(lines.get(0), lines.get(1));
	}
}
