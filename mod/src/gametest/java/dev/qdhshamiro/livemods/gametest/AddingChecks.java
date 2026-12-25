package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.library.Installer.Report;
import dev.qdhshamiro.livemods.engine.library.Library.Place;

/** Puts jars into the folder for mods while the world is open and lets them join, like a player. */
final class AddingChecks {
	private static final Path GAME = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
	private static final Path MODS = GAME.resolve("mods");
	private static final String LATE = "livemods-late";
	private static final String PACK = "livemods-pack";
	private static final Duration LONG = Duration.ofSeconds(60);

	private AddingChecks() {
	}

	static void run(ClientGameTestContext context) throws IOException {
		addMod(context);
		addPack(context);
	}

	/** A mod with a bit of everything. It changes a class in use, so it has to wait for Boost. */
	private static void addMod(ClientGameTestContext context) throws IOException {
		Path jar = MODS.resolve(LATE + ".jar");
		Files.copy(GAME.resolve("late").resolve(LATE + ".jar"), jar, StandardCopyOption.REPLACE_EXISTING);
		// from an earlier time with this mod, the game itself drops this line when it saves
		Files.writeString(GAME.resolve("options.txt"), "key_key.livemods-late:key.keyboard.f7\n", StandardOpenOption.APPEND);
		String name = jar.getFileName().toString();
		if (!waiting().equals(List.of(name))) throw new AssertionError("waiting: " + waiting());

		if (!LiveMods.settings().boost()) {
			Report later = join(context, jar);
			if (later.later() == null) throw new AssertionError("joined without Boost");
			command(context, "livemods boost on");
		}
		command(context, "livemods add " + name);
		await(context, LATE, () -> FabricLoader.getInstance().isModLoaded(LATE));
		context.waitTicks(20);
		if (!waiting().isEmpty()) throw new AssertionError("still waiting: " + waiting());
		LateChecks.run(context);
	}

	/** Items are put together while the game loads, so this one brings the loading screen. */
	private static void addPack(ClientGameTestContext context) throws IOException {
		Path jar = MODS.resolve(PACK + ".jar");
		write(jar, Map.of("fabric.mod.json", "{\"schemaVersion\": 1, \"id\": \"" + PACK + "\", \"version\": \"1.0.0\"}",
				"assets/" + PACK + "/items/thing.json", "{\"model\": {\"type\": \"minecraft:empty\"}}"));
		Report added = join(context, jar);
		if (added.later() != null || !added.outcome().problems().isEmpty()) throw new AssertionError(added);
		Identifier thing = Identifier.fromNamespaceAndPath(PACK, "items/thing.json");
		await(context, "the loading screen", () -> context.computeOnClient(client -> client.getOverlay() == null && client.getResourceManager().getResource(thing).isPresent()));
	}

	private static Report join(ClientGameTestContext context, Path jar) {
		CompletableFuture<Report> report = context.computeOnClient(client -> LiveMods.installer().join(jar));
		await(context, jar.getFileName().toString(), report::isDone);
		return report.join();
	}

	/** Names of the jars in the folder for mods that the game does not run. */
	private static List<String> waiting() throws IOException {
		return LiveMods.library().scan().stream().filter(item -> item.place() == Place.WAITING).map(item -> item.jar().getFileName().toString()).toList();
	}

	static void write(Path jar, Map<String, String> files) {
		try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (Map.Entry<String, String> file : files.entrySet()) {
				zip.putNextEntry(new ZipEntry(file.getKey()));
				zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static void command(ClientGameTestContext context, String command) {
		context.runOnClient(client -> client.getConnection().sendCommand(command));
		context.waitTicks(3);
	}

	/** Ticks go by faster than usual in a test, the work in the background does not. */
	static void await(ClientGameTestContext context, String what, BooleanSupplier done) {
		long end = System.nanoTime() + LONG.toNanos();
		while (!done.getAsBoolean()) {
			if (System.nanoTime() > end) throw new AssertionError("Waited in vain for " + what + ", overlay " + context.computeOnClient(client -> client.getOverlay()));
			context.waitTick();
			try {
				Thread.sleep(5);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new AssertionError(e);
			}
		}
	}
}
