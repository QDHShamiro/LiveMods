package dev.qdhshamiro.livemods.engine.restart;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * A tiny program of its own. It waits until the game has ended, moves the jars the game had locked, and starts the game
 * again. If the game then crashes before it is ready, the jars go back and it starts once more.
 *
 * <p>Only this one class file is copied out of the mod, so it must not use any other class of LiveMods and must not have
 * nested ones. The command contains the login of the player: it comes in through a pipe and is never written anywhere.
 */
public final class RestartHelper {
	/** First line of the result file. */
	public static final String DONE = "done";
	public static final String RESCUED = "rescued";
	public static final String CRASHED = "crashed";

	private static final int EXIT_SECONDS = Integer.getInteger("livemods.helper.exitSeconds", 120);
	private static final int MOVE_SECONDS = Integer.getInteger("livemods.helper.moveSeconds", 15);

	private RestartHelper() {
	}

	public static void main(String[] args) throws Exception {
		long game;
		Path folder;
		Path ready;
		Path result;
		List<Path> from = new ArrayList<>();
		List<Path> to = new ArrayList<>();
		List<String> command = new ArrayList<>();
		try (DataInputStream in = new DataInputStream(System.in)) {
			game = in.readLong();
			folder = Path.of(read(in));
			ready = Path.of(read(in));
			result = Path.of(read(in));
			for (int i = in.readInt(); i > 0; i--) {
				from.add(Path.of(read(in)));
				to.add(Path.of(read(in)));
			}
			for (int i = in.readInt(); i > 0; i--) command.add(read(in));
		}

		Optional<ProcessHandle> running = ProcessHandle.of(game);
		if (running.isPresent()) {
			log("waiting for the game to end");
			try {
				running.get().onExit().get(EXIT_SECONDS, TimeUnit.SECONDS);
			} catch (java.util.concurrent.TimeoutException e) {
				log("it did not end, nothing was changed");
				return;
			}
		}

		List<String> problems = new ArrayList<>();
		move(from, to, problems);
		if (command.isEmpty()) {
			write(result, DONE, problems);
			return;
		}
		if (run(command, folder, ready)) {
			write(result, DONE, problems);
			return;
		}
		if (from.isEmpty()) {
			write(result, CRASHED, problems);
			return;
		}
		log("the game crashed while it started, taking the changes back");
		java.util.Collections.reverse(from);
		java.util.Collections.reverse(to);
		move(to, from, problems);
		// first the result, the game wants to tell the player about it
		write(result, RESCUED, problems);
		if (!run(command, folder, ready)) write(result, CRASHED, problems);
	}

	/** @return false if the game crashed before it said that it is ready */
	private static boolean run(List<String> command, Path folder, Path ready) throws IOException, InterruptedException {
		Files.deleteIfExists(ready);
		Process process = new ProcessBuilder(command).directory(folder.toFile())
				.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
		process.getOutputStream().close();
		long start = System.nanoTime();
		log("started the game, process " + process.pid());
		while (!process.waitFor(200, TimeUnit.MILLISECONDS)) {
			if (!Files.exists(ready)) continue;
			log("ready after " + TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start) + " s");
			return true;
		}
		log("the game ended with " + process.exitValue());
		// somebody who closes the window while it loads gets a 0, that is no crash
		return process.exitValue() == 0 || Files.exists(ready);
	}

	private static void move(List<Path> from, List<Path> to, List<String> problems) throws InterruptedException {
		for (int i = 0; i < from.size(); i++) {
			Path source = from.get(i);
			Path target = to.get(i);
			String problem = null;
			// Windows and virus scanners hold on to a jar for a moment
			for (long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(MOVE_SECONDS);;) {
				try {
					if (Files.exists(target)) {
						problem = "already there: " + target;
						break;
					}
					Files.createDirectories(target.toAbsolutePath().getParent());
					Files.move(source, target);
					problem = null;
					break;
				} catch (java.nio.file.NoSuchFileException e) {
					problem = "not found: " + source;
					break;
				} catch (IOException e) {
					problem = e.toString();
					if (System.nanoTime() > end) break;
					Thread.sleep(200);
				}
			}
			log(problem == null ? "moved " + source + " to " + target : problem);
			if (problem != null) problems.add(problem);
		}
	}

	private static void write(Path result, String state, List<String> problems) throws IOException {
		List<String> lines = new ArrayList<>(problems);
		lines.add(0, state);
		Files.createDirectories(result.toAbsolutePath().getParent());
		Files.write(result, lines);
		log(state);
	}

	private static String read(DataInputStream in) throws IOException {
		byte[] text = new byte[in.readInt()];
		in.readFully(text);
		return new String(text, StandardCharsets.UTF_8);
	}

	private static void log(String line) {
		System.out.println(LocalTime.now().withNano(0) + " " + line.replace(System.getProperty("user.home") + File.separator, "~" + File.separator));
	}
}
