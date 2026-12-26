package dev.qdhshamiro.livemods.engine.restart;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Starts the {@link RestartHelper} and reads what it did. */
public final class QuickRestart {
	/** @param rescued the changes made the game crash and were taken back */
	public record Result(boolean rescued, boolean crashed, List<String> problems) {
	}

	static final String RESULT = "restart-result.txt";

	private final Path game;
	private final Path folder;
	private final Path ready;
	private final Path result;

	/** @param game folder of the game, LiveMods keeps its files in {@code livemods} in there */
	public QuickRestart(Path game) {
		this.game = game.toAbsolutePath();
		folder = this.game.resolve("livemods");
		ready = folder.resolve("ready");
		result = folder.resolve(RESULT);
	}

	/**
	 * Call this right before the game ends.
	 *
	 * @param moves   what to rename once no file is locked any more, in this order
	 * @param command see {@link GameCommand}, empty to only move files
	 */
	public Process prepare(Map<Path, Path> moves, List<String> command) throws IOException {
		return prepare(ProcessHandle.current().pid(), moves, command, List.of());
	}

	Process prepare(long gameProcess, Map<Path, Path> moves, List<String> command, List<String> options) throws IOException {
		Files.deleteIfExists(result);
		Process helper = launch(folder, RestartHelper.class, "restart.log", options);
		try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(helper.getOutputStream()))) {
			out.writeLong(gameProcess);
			write(out, game.toString());
			write(out, ready.toString());
			write(out, result.toString());
			out.writeInt(moves.size());
			for (Map.Entry<Path, Path> move : moves.entrySet()) {
				write(out, move.getKey().toAbsolutePath().toString());
				write(out, move.getValue().toAbsolutePath().toString());
			}
			out.writeInt(command.size());
			for (String part : command) write(out, part);
		}
		return helper;
	}

	/**
	 * Copies the helpers out of the mod and starts one as a program of its own, with its output in {@code log}.
	 *
	 * @param folder the folder of LiveMods in the game
	 */
	static Process launch(Path folder, Class<?> main, String log, List<String> options) throws IOException {
		Path classes = folder.resolve("helper");
		// every helper may need what the first one does
		for (Class<?> helper : List.of(RestartHelper.class, RescueHelper.class)) copy(helper, classes);

		String java = ProcessHandle.current().info().command().orElseGet(() -> System.getProperty("java.home") + "/bin/java");
		List<String> start = new java.util.ArrayList<>(List.of(java, "-Xmx32m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Xshare:auto"));
		start.addAll(options);
		start.addAll(List.of("-cp", classes.toString(), main.getName()));
		ProcessBuilder builder = new ProcessBuilder(start).directory(folder.toFile()).redirectErrorStream(true)
				.redirectOutput(folder.resolve(log).toFile());
		// would print a line for every option into the log, or slow down the start
		builder.environment().keySet().removeAll(List.of("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS"));
		return builder.start();
	}

	private static void copy(Class<?> helper, Path classes) throws IOException {
		Path file = classes.resolve(helper.getName().replace('.', '/') + ".class");
		try (InputStream in = helper.getResourceAsStream(helper.getSimpleName() + ".class")) {
			if (in == null) throw new IOException("The helper is missing in the jar of LiveMods");
			byte[] content = in.readAllBytes();
			// another helper may run from this file right now
			if (Files.exists(file) && java.util.Arrays.equals(content, Files.readAllBytes(file))) return;
			Files.createDirectories(file.getParent());
			Files.write(file, content);
		}
	}

	/** Tells a waiting helper that the game did not crash. */
	public void ready() throws IOException {
		Files.createDirectories(folder);
		Files.write(ready, new byte[0]);
	}

	/** What the last helper did, once. */
	public Optional<Result> takeResult() throws IOException {
		if (!Files.exists(result)) return Optional.empty();
		List<String> lines = Files.readAllLines(result);
		Files.delete(result);
		if (lines.isEmpty()) return Optional.empty();
		String state = lines.get(0);
		return Optional.of(new Result(state.equals(RestartHelper.RESCUED), state.equals(RestartHelper.CRASHED), List.copyOf(lines.subList(1, lines.size()))));
	}

	static void write(DataOutputStream out, String text) throws IOException {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		out.writeInt(bytes.length);
		out.write(bytes);
	}
}
