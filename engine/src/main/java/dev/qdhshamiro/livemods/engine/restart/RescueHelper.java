package dev.qdhshamiro.livemods.engine.restart;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A tiny program of its own. It watches the game right after a mod has joined it. If the game crashes or freezes, it puts
 * the new jars away, starts the game again and leaves a note about what happened. See {@link Rescue} for the other side.
 *
 * <p>Like {@link RestartHelper}, whose class file it needs, it is copied out of the mod: no other class of LiveMods and no
 * nested ones. The command contains the login of the player: it comes in through a pipe and is never written anywhere.
 */
public final class RescueHelper {
	static final byte ARM = 'a';
	static final byte BEAT = 'b';
	static final byte LOADING = 'l';
	static final byte PLACE = 'p';
	static final byte RELEASE = 'r';
	static final byte SECOND = 's';
	static final byte CLOSED = 'c';
	private static final String END = "end";

	/** Without a sign of life for this long, the game is frozen. */
	private static final long HANG = seconds("livemods.rescue.hangSeconds", 30);
	/** A loading screen may stand still much longer, and so may a game that takes new mods. */
	private static final long LOADING_HANG = seconds("livemods.rescue.loadingSeconds", 180);
	/** One step of the clock never counts for more, so the time a computer sleeps does not count. */
	private static final long LARGEST_STEP = TimeUnit.SECONDS.toNanos(2);

	private RescueHelper() {
	}

	private static long seconds(String property, int otherwise) {
		return TimeUnit.SECONDS.toNanos(Integer.getInteger(property, otherwise));
	}

	public static void main(String[] args) throws Exception {
		DataInputStream in = new DataInputStream(new BufferedInputStream(System.in));
		long pid = in.readLong();
		Path folder = Path.of(RestartHelper.read(in));
		Path note = Path.of(RestartHelper.read(in));
		boolean watchHang = in.readBoolean();
		List<String> command = new ArrayList<>();
		for (int i = in.readInt(); i > 0; i--) command.add(RestartHelper.read(in));

		BlockingQueue<String[]> messages = new LinkedBlockingQueue<>();
		Thread reader = new Thread(() -> listen(in, messages));
		reader.setDaemon(true);
		reader.start();
		ProcessHandle game = ProcessHandle.of(pid).orElse(null);

		/* jar, id, version, name and hash of what joined */
		Map<String, String[]> joined = new LinkedHashMap<>();
		String[] place = {"", ""};
		long second = 0;
		boolean isLoading = false;
		boolean isCut = false;
		long silent = 0;
		long gone = 0;
		long before = System.nanoTime();
		boolean isFrozen = false;
		while (true) {
			String[] message = messages.poll(200, TimeUnit.MILLISECONDS);
			long now = System.nanoTime();
			long step = Math.min(now - before, LARGEST_STEP);
			before = now;
			silent += step;
			if (message != null) {
				switch (message[0]) {
					case "a" -> joined.put(message[1], message);
					case "r" -> joined.remove(message[1]);
					case "p" -> place = new String[] {message[1], message[2]};
					case "s" -> second = Long.parseLong(message[1]);
					case "c" -> {
						RestartHelper.log("nothing to do");
						return;
					}
					case END -> isCut = true;
					default -> isLoading = message[0].equals("l");
				}
				if (!message[0].equals(END)) silent = 0;
				continue;
			}
			if (game == null || !game.isAlive()) {
				gone += step;
				// what the game has said last may still be on its way
				if (isCut || gone > LARGEST_STEP) break;
			} else if (isCut) {
				// without the pipe there is no telling whether it is frozen
				if (silent > LOADING_HANG) return;
			} else if (watchHang && !joined.isEmpty() && silent > (isLoading ? LOADING_HANG : HANG)) {
				isFrozen = true;
				break;
			}
		}
		if (joined.isEmpty()) {
			RestartHelper.log("nothing to do");
			return;
		}

		RestartHelper.log("the game " + (isFrozen ? "is frozen" : "has crashed"));
		// a waiting second game would take over as soon as this one has ended
		if (second != 0) end(ProcessHandle.of(second).orElse(null));
		if (isFrozen) end(game);
		putAway(joined, note, isFrozen);
		if (!place[0].isEmpty()) command.addAll(List.of(place));
		Process next = new ProcessBuilder(command).directory(folder.toFile())
				.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
		next.getOutputStream().close();
		RestartHelper.log("started the game, process " + next.pid());
	}

	private static void end(ProcessHandle process) throws InterruptedException {
		if (process == null) return;
		process.destroyForcibly();
		try {
			process.onExit().get(10, TimeUnit.SECONDS);
		} catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
			RestartHelper.log("process " + process.pid() + " does not end");
		}
	}

	/** Gives the jars a name the loader ignores and writes down which mods they are. */
	private static void putAway(Map<String, String[]> joined, Path note, boolean isFrozen) throws IOException, InterruptedException {
		List<Path> from = new ArrayList<>();
		List<Path> to = new ArrayList<>();
		List<String> lines = new ArrayList<>();
		lines.add(isFrozen ? "frozen" : "crashed");
		for (String[] mod : joined.values()) {
			Path jar = Path.of(mod[1]);
			String name = jar.getFileName().toString();
			Path target = jar.resolveSibling(name + ".disabled");
			for (int i = 2; Files.exists(target); i++) target = jar.resolveSibling(name.replaceFirst("\\.jar$", "") + "-" + i + ".jar.disabled");
			from.add(jar);
			to.add(target);
			lines.add(String.join("\t", mod[2], mod[3], mod[4], mod[5]));
		}
		RestartHelper.move(from, to, new ArrayList<>());
		Files.createDirectories(note.toAbsolutePath().getParent());
		Files.write(note, lines);
	}

	private static void listen(DataInputStream in, BlockingQueue<String[]> messages) {
		try {
			while (true) {
				byte type = in.readByte();
				String[] message = new String[1 + (type == ARM ? 5 : type == PLACE ? 2 : type == RELEASE || type == SECOND ? 1 : 0)];
				message[0] = String.valueOf((char) type);
				for (int i = 1; i < message.length; i++) message[i] = RestartHelper.read(in);
				messages.add(message);
			}
		} catch (IOException e) {
			messages.add(new String[] {END});
		}
	}
}
