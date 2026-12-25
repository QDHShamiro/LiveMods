package dev.qdhshamiro.livemods;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModOrigin;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import dev.qdhshamiro.livemods.engine.boost.Boost;
import dev.qdhshamiro.livemods.engine.boost.NotLiveException;
import dev.qdhshamiro.livemods.engine.change.Changes.Outcome;
import dev.qdhshamiro.livemods.engine.load.NewMods;

/** Brings mods from the folder for mods into the running game. */
public final class Adding {
	private static final Path GAME = FabricLoader.getInstance().getGameDir();
	private static CompletableFuture<Outcome> last = CompletableFuture.completedFuture(null);

	private Adding() {
	}

	public static Path folder() {
		return GAME.resolve("mods").toAbsolutePath().normalize();
	}

	/** Jars in the folder for mods that the game does not run. */
	public static List<Path> waiting() throws IOException {
		Set<Path> running = FabricLoader.getInstance().getAllMods().stream().filter(mod -> mod.getOrigin().getKind() == ModOrigin.Kind.PATH)
				.flatMap(mod -> mod.getOrigin().getPaths().stream()).map(path -> path.toAbsolutePath().normalize()).collect(Collectors.toSet());
		try (Stream<Path> files = Files.list(folder())) {
			return files.filter(file -> file.toString().endsWith(".jar") && !running.contains(file)).sorted().toList();
		}
	}

	/**
	 * Checks the mods in the background and lets them join between two ticks. One call after the other, because the next
	 * mod may need this one. Call this on the main thread of the game.
	 *
	 * @param jars in the folder for mods, the one the player wants first
	 * @return done on the main thread, with a {@link NotLiveException} if they need a restart
	 */
	public static CompletableFuture<Outcome> start(List<Path> jars) {
		Minecraft client = Minecraft.getInstance();
		boolean boost = LiveMods.settings().boost();
		CompletableFuture<Outcome> done = new CompletableFuture<>();
		last.whenCompleteAsync((before, problem) -> {
			try {
				if (boost) Boost.start(GAME.resolve("livemods"));
				NewMods found = LiveMods.changes().look(jars);
				client.schedule(() -> join(found, done));
			} catch (IOException | NotLiveException | RuntimeException | LinkageError e) {
				client.schedule(() -> done.completeExceptionally(e));
			}
		}, Util.ioPool());
		last = done;
		return done;
	}

	private static void join(NewMods found, CompletableFuture<Outcome> done) {
		try {
			done.complete(LiveMods.changes().add(found));
		} catch (NotLiveException | RuntimeException | LinkageError e) {
			done.completeExceptionally(e);
		}
	}
}
