package dev.qdhshamiro.livemods.engine.restart;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.library.JarInfo;

/**
 * The side of the game of the {@link RescueHelper}: before a mod joins, {@link #prepare} and {@link #watch}, then
 * {@link #beat} with every frame until the time is over. Nothing here may keep the game from running.
 */
public final class Rescue {
	/** @param hash of the jar, see {@link #hash}. All parts are empty for a jar that only came along with another one */
	public record Mod(String id, String version, String name, String hash) {
	}

	/** Why the helper has started the game again, and without which mods. */
	public record Note(boolean frozen, List<Mod> mods) {
		/** What the player reads. */
		public String message() {
			return String.join(" or ", mods.stream().map(Mod::name).toList()) + (frozen ? " froze" : " crashed") + " the game, so "
					+ (mods.size() == 1 ? "it is" : "they are") + " off again.";
		}
	}

	static final String NOTE = "rescue.txt";
	private static final long SECOND = TimeUnit.SECONDS.toNanos(1);
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");

	private record Helper(Process process, DataOutputStream out) {
	}

	private record Jar(Path file, Mod mod) {
	}

	private final Path game;
	private final Path folder;
	private final Supplier<List<String>> command;
	private final Supplier<GameCommand.Place> place;
	private final BooleanSupplier loading;
	private final List<String> options;
	private final int watchSeconds;
	private CompletableFuture<Helper> helper;
	private List<Jar> jars = List.of();
	private GameCommand.Place told;
	private long secondGame;
	private boolean wasLoading;
	private long last;
	private int beats;

	/**
	 * @param game    folder of the game, LiveMods keeps its files in {@code livemods} in there
	 * @param command starts this game again, see {@link GameCommand}, without a place
	 * @param place   where the player is now, null while a world closes: a crash does that too, and then the last one counts
	 * @param loading whether a loading screen is up
	 */
	public Rescue(Path game, Supplier<List<String>> command, Supplier<GameCommand.Place> place, BooleanSupplier loading) {
		this(game, command, place, loading, List.of(), 60);
	}

	Rescue(Path game, Supplier<List<String>> command, Supplier<GameCommand.Place> place, BooleanSupplier loading, List<String> options, int watchSeconds) {
		this.game = game.toAbsolutePath();
		folder = this.game.resolve("livemods");
		this.command = command;
		this.place = place;
		this.loading = loading;
		this.options = options;
		this.watchSeconds = watchSeconds;
	}

	/**
	 * Starts the helper beside the caller and reads what the jars are. Call it off the main thread while the jars are
	 * checked, so that nobody waits for it.
	 *
	 * @param files that are about to join, the mod the player wants first
	 */
	public void prepare(List<Path> files) {
		List<Jar> read = new ArrayList<>();
		for (Path file : files) {
			try {
				Mod mod = new Mod("", "", "", "");
				// the first one is the mod the player wants, the others come along
				if (read.isEmpty()) {
					JarInfo about = JarInfo.read(file);
					mod = new Mod(about.id(), about.version(), about.name(), hash(file));
				}
				read.add(new Jar(file.toAbsolutePath(), mod));
			} catch (IOException e) {
				LOG.warn("No rescue for {}: {}", file, e.toString());
			}
		}
		synchronized (this) {
			jars = read;
			running();
		}
	}

	/** Right before the prepared jars join. From now on a crash or a freeze brings the game back without them. */
	public synchronized void watch() {
		try {
			Helper to = running().get(10, TimeUnit.SECONDS);
			for (Jar jar : jars) send(to.out(), RescueHelper.ARM, jar.file().toString(), jar.mod().id(), jar.mod().version(), jar.mod().name(), jar.mod().hash());
			if (secondGame != 0) send(to.out(), RescueHelper.SECOND, String.valueOf(secondGame));
			told = null;
			tellPlace(to);
			// no frame until they are in, and hundreds of new blocks take a slow computer longer than a frozen game gets
			to.out().writeByte(RescueHelper.LOADING);
			to.out().flush();
			wasLoading = true;
			beats = 0;
			last = System.nanoTime();
		} catch (IOException | java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
			LOG.warn("No rescue if this mod crashes the game", e);
			drop();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/** The prepared jars do not join after all. */
	public synchronized void release() {
		for (Jar jar : jars) tell(RescueHelper.RELEASE, jar.file().toString());
	}

	/** Another game waits to take over, it must not do that after a crash. */
	public synchronized void second(long process) {
		secondGame = process;
		tell(RescueHelper.SECOND, String.valueOf(process));
	}

	/** With every frame of the game, on its main thread. Says once a second that it still runs. */
	public synchronized void beat() {
		if (helper == null) return;
		boolean isLoading = loading.getAsBoolean();
		long now = System.nanoTime();
		if (now - last < SECOND && isLoading == wasLoading) return;
		if (!isLoading && now - last >= SECOND) beats++;
		if (now - last >= SECOND) last = now;
		wasLoading = isLoading;
		if (beats >= watchSeconds) {
			closed();
			return;
		}
		Helper to = helper.getNow(null);
		if (to == null) return;
		try {
			tellPlace(to);
		} catch (IOException e) {
			LOG.warn("The rescue helper is gone", e);
			drop();
			return;
		}
		tell(isLoading ? RescueHelper.LOADING : RescueHelper.BEAT);
	}

	/** The player closes the game, or the time is over: the helper has nothing to do any more. */
	public synchronized void closed() {
		tell(RescueHelper.CLOSED);
		drop();
	}

	private CompletableFuture<Helper> running() {
		if (helper != null && (!helper.isDone() || !helper.isCompletedExceptionally() && helper.join().process().isAlive())) return helper;
		beats = 0;
		last = System.nanoTime();
		CompletableFuture<Helper> starting = new CompletableFuture<>();
		Thread thread = new Thread(() -> {
			try {
				starting.complete(start(ProcessHandle.current().pid()));
			} catch (IOException | RuntimeException e) {
				LOG.warn("The rescue helper does not start", e);
				starting.completeExceptionally(e);
			}
		}, "LiveMods rescue");
		thread.setDaemon(true);
		thread.start();
		return helper = starting;
	}

	private Helper start(long pid) throws IOException {
		Process process = QuickRestart.launch(folder, RescueHelper.class, "rescue.log", options);
		DataOutputStream out = new DataOutputStream(new BufferedOutputStream(process.getOutputStream()));
		out.writeLong(pid);
		QuickRestart.write(out, game.toString());
		QuickRestart.write(out, folder.resolve(NOTE).toString());
		// a debugger stops the game for as long as it likes
		out.writeBoolean(ManagementFactory.getRuntimeMXBean().getInputArguments().stream().noneMatch(argument -> argument.contains("jdwp")));
		List<String> parts = command.get();
		out.writeInt(parts.size());
		for (String part : parts) QuickRestart.write(out, part);
		out.flush();
		return new Helper(process, out);
	}

	private void tellPlace(Helper to) throws IOException {
		GameCommand.Place here = place.get();
		if (here == null || here.equals(told)) return;
		told = here;
		boolean isMenu = here.option() == null;
		send(to.out(), RescueHelper.PLACE, isMenu ? "" : here.option(), isMenu ? "" : here.value());
	}

	private void tell(byte type, String... values) {
		Helper to = helper == null || helper.isCompletedExceptionally() ? null : helper.getNow(null);
		if (to == null) return;
		try {
			send(to.out(), type, values);
			to.out().flush();
		} catch (IOException e) {
			LOG.warn("The rescue helper is gone", e);
			drop();
		}
	}

	private static void send(DataOutputStream out, byte type, String... values) throws IOException {
		out.writeByte(type);
		for (String value : values) QuickRestart.write(out, value.replace('\t', ' ').replace('\n', ' '));
	}

	private void drop() {
		Helper to = helper == null || helper.isCompletedExceptionally() ? null : helper.getNow(null);
		helper = null;
		if (to == null) return;
		try {
			to.out().close();
		} catch (IOException e) {
			LOG.debug("The rescue helper has closed its end already: {}", e.toString());
		}
	}

	/** What the helper has done since this was asked last. */
	public static Optional<Note> take(Path game) throws IOException {
		Path file = game.resolve("livemods").resolve(NOTE);
		if (!Files.exists(file)) return Optional.empty();
		List<String> lines = Files.readAllLines(file);
		Files.delete(file);
		List<Mod> mods = new ArrayList<>();
		for (int i = 1; i < lines.size(); i++) {
			String[] parts = lines.get(i).split("\t", -1);
			if (parts.length == 4 && !parts[0].isEmpty()) mods.add(new Mod(parts[0], parts[1], parts[2], parts[3]));
		}
		return mods.isEmpty() ? Optional.empty() : Optional.of(new Note(lines.get(0).equals("frozen"), mods));
	}

	/** Tells one jar from every other, also from a newer build with the same version. */
	public static String hash(Path jar) throws IOException {
		try (InputStream in = Files.newInputStream(jar)) {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] part = new byte[1 << 16];
			for (int length = in.read(part); length >= 0; length = in.read(part)) digest.update(part, 0, length);
			return HexFormat.of().formatHex(digest.digest(), 0, 16);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
