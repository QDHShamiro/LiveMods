package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
//? if >=1.21.9
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.resources.Identifier;

//? if <26.3
import org.lwjgl.glfw.GLFW;
//? else
//import org.lwjgl.sdl.SDLKeyboard;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.menu.MenuScreen;
import dev.qdhshamiro.livemods.probe.Probe;

/** Uses the menu with the mouse and the keys, like a player. */
final class MenuChecks {
	private static final Path GAME = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
	private static final String PROBE = "LiveMods probe";
	/** Nobody answers there. {@code gametest.py} gives it a profile that turns the probe off. */
	private static final String SERVER = "127.0.0.1:1";

	private MenuChecks() {
	}

	static void onTitle(ClientGameTestContext context) throws IOException {
		String pack = "\u65E5\u672C pack.zip"; // the menu has no letters for the start of this
		//? if >=1.21.9
		String formats = "\"min_format\": 75, \"max_format\": 9999";
		//? else
		//String formats = "\"pack_format\": 46, \"supported_formats\": [46, 9999]";
		AddingChecks.write(GAME.resolve("resourcepacks").resolve(pack), Map.of("pack.mcmeta", "{\"pack\": {\"description\": \"For the test\", " + formats + "}}"));
		context.getInput().resizeWindow(1600, 900);
		context.waitForScreen(TitleScreen.class);
		context.waitTicks(40);
		context.takeScreenshot("livemods-title");
		context.clickScreenButton("LiveMods");
		context.waitForScreen(MenuScreen.class);
		sees(context, PROBE);
		context.takeScreenshot("livemods-mods");
		measure(context);
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.waitForScreen(TitleScreen.class);

		drop(context);
		loadProfile(context);
		click(context, "Profiles");
		context.waitTicks(20);
		context.takeScreenshot("livemods-profiles");
		click(context, "Settings");
		context.waitTicks(20);
		context.takeScreenshot("livemods-settings");
		click(context, "Packs");
		sees(context, pack);
		click(context, pack);
		AddingChecks.await(context, "the pack", () -> isLoaded(context, pack, true));
		context.waitTicks(20);
		context.takeScreenshot("livemods-packs");
		click(context, pack);
		AddingChecks.await(context, "the time without the pack", () -> isLoaded(context, pack, false));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(TitleScreen.class);
		joinServer(context);
	}

	private static boolean isLoaded(ClientGameTestContext context, String pack, boolean on) {
		return context.computeOnClient(client -> client.getOverlay() == null && client.getResourcePackRepository().getSelectedIds().contains("file/" + pack) == on);
	}

	/** A file that is dropped onto the window only comes in after a question. */
	private static void drop(ClientGameTestContext context) throws IOException {
		Path jar = GAME.resolve("dropped.jar");
		AddingChecks.write(jar, Map.of("fabric.mod.json", "{\"schemaVersion\": 1, \"id\": \"dropped\", \"version\": \"1.0.0\"}"));
		context.runOnClient(client -> client.screen.onFilesDrop(List.of(jar)));
		context.waitForScreen(MenuScreen.class);
		sees(context, "Add this file?");
		context.waitTicks(20);
		context.takeScreenshot("livemods-drop");
		click(context, "Cancel");
		if (Shown.find("Add this file?").isPresent()) throw new AssertionError("The question is still there");
		if (Files.exists(GAME.resolve("mods/dropped.jar"))) throw new AssertionError("The mod came in without a yes");
	}

	/** The mods of another launcher join the running game, and two steps back everything is as before. */
	private static void loadProfile(ClientGameTestContext context) throws IOException {
		Path folder = GAME.resolve("other/Loaded profile");
		Files.createDirectories(folder.resolve("mods"));
		for (String id : List.of("loaded_one", "loaded_two")) {
			AddingChecks.write(folder.resolve("mods").resolve(id + ".jar"), Map.of("fabric.mod.json", "{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"1.0.0\"}"));
		}
		context.runOnClient(client -> client.screen.onFilesDrop(List.of(folder)));
		sees(context, "Add this file?");
		click(context, "Add");
		AddingChecks.await(context, "the mods of the profile", () -> FabricLoader.getInstance().isModLoaded("loaded_one") && FabricLoader.getInstance().isModLoaded("loaded_two") && Gates.isOn("loaded_two"));
		if (Gates.isOn(Probe.ID)) throw new AssertionError("The profile did not turn the probe off");
		context.waitTicks(20);
		context.takeScreenshot("livemods-loaded");
		undo(context);
		context.waitTicks(5);
		if (Gates.isOn("loaded_one")) throw new AssertionError("The mods of the profile are still on");
		undo(context);
		AddingChecks.await(context, "the probe", () -> Gates.isOn(Probe.ID));
	}

	/** The profile goes on while the game connects, and back as soon as that has failed. */
	private static void joinServer(ClientGameTestContext context) {
		boolean isOn = context.computeOnClient(client -> {
			ConnectScreen.startConnecting(client.screen, client, ServerAddress.parseString(SERVER), new ServerData("Test", SERVER, ServerData.Type.OTHER), false, null);
			return Gates.isOn(Probe.ID);
		});
		if (isOn) throw new AssertionError("The profile of the server did not go on");
		AddingChecks.await(context, "the end of the connection", () -> context.computeOnClient(client -> client.screen instanceof DisconnectedScreen));
		context.waitTicks(3);
		if (!Gates.isOn(Probe.ID)) throw new AssertionError("The profile of the server is still on");
		context.setScreen(TitleScreen::new);
	}

	static void inWorld(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.waitForScreen(MenuScreen.class);
		click(context, "Mods"); // it opens where it was closed
		sees(context, PROBE);
		click(context, PROBE);
		if (Gates.isOn(Probe.ID)) throw new AssertionError("The click did not turn the probe off");
		context.waitTicks(20);
		context.takeScreenshot("livemods-world");
		undo(context);
		context.waitTicks(3);
		if (!Gates.isOn(Probe.ID)) throw new AssertionError("Control and Z did not turn the probe on again");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.runOnClient(client -> {
			if (client.screen != null) throw new AssertionError(client.screen + " is still open");
		});

		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(3);
		context.takeScreenshot("livemods-pause");
		context.clickScreenButton("LiveMods");
		context.waitForScreen(MenuScreen.class);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(PauseScreen.class);
		context.setScreen(() -> null);
		AddingChecks.command(context, "livemods");
		context.waitForScreen(MenuScreen.class);
		context.setScreen(() -> null);
	}

	/** Control and Z. The keys of a test never say that control is down, so the menu gets this one directly. */
	private static void undo(ClientGameTestContext context) {
		//? if >=26.4
		//context.runOnClient(client -> client.screen.keyPressed(new KeyEvent(keyFor("z"), 'z', InputConstants.MOD_CONTROL, false)));
		//? if >=26.3 <26.4
		//context.runOnClient(client -> client.screen.keyPressed(new KeyEvent(keyFor("z"), 'z', InputConstants.MOD_CONTROL)));
		//? if >=1.21.9 <26.3
		context.runOnClient(client -> client.screen.keyPressed(new KeyEvent(keyFor("z"), 0, InputConstants.MOD_CONTROL)));
		//? if <1.21.9 {
		/*context.getInput().holdControl();
		context.getInput().pressKey(keyFor("z"));
		context.getInput().releaseControl();
		*///?}
	}

	/** Which key that is depends on the keyboard. */
	private static int keyFor(String label) {
		IntStream keys = IntStream.rangeClosed(InputConstants.KEY_A, InputConstants.KEY_Z);
		//? if <26.3
		return keys.filter(key -> label.equals(GLFW.glfwGetKeyName(key, 0))).findFirst().orElse(label.toUpperCase().charAt(0));
		//? else
		//return keys.filter(key -> label.charAt(0) == SDLKeyboard.SDL_GetKeyFromScancode(key, (short) 0, false)).findFirst().orElseThrow();
	}

	private static void sees(ClientGameTestContext context, String text) {
		BooleanSupplier shows = () -> context.computeOnClient(client -> Shown.find(text).isPresent());
		try {
			AddingChecks.await(context, text, shows);
		} catch (AssertionError e) {
			context.takeScreenshot("livemods-missing");
			throw new AssertionError(text + " is not in " + Shown.all(), e);
		}
	}

	private static void click(ClientGameTestContext context, String text) {
		sees(context, text);
		double[] place = context.computeOnClient(client -> {
			Shown.Text shown = Shown.find(text).orElseThrow();
			Window window = client.getWindow();
			return new double[] {(shown.x() + 3) * shown.scale() * window.getScreenWidth() / window.getWidth(),
					(shown.baseline() - 3) * shown.scale() * window.getScreenHeight() / window.getHeight()};
		});
		context.getInput().setCursorPos(place[0], place[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	/** How long the game needs for a frame of the menu, and for its letters each time it loads resources. */
	private static void measure(ClientGameTestContext context) throws IOException {
		List<Double> frames = new ArrayList<>();
		long[] start = new long[1];
		context.runOnClient(client -> {
			//? if <26.4 {
			ScreenEvents.beforeRender(client.screen).register((screen, graphics, x, y, partial) -> start[0] = System.nanoTime());
			ScreenEvents.afterRender(client.screen).register((screen, graphics, x, y, partial) -> frames.add((System.nanoTime() - start[0]) / 1e6));
			//?} else {
			/*ScreenEvents.beforeRender(client.screen).register((screen, graphics) -> start[0] = System.nanoTime());
			ScreenEvents.afterRender(client.screen).register((screen, graphics) -> frames.add((System.nanoTime() - start[0]) / 1e6));
			*///?}
		});
		context.waitTicks(200);
		List<Double> sorted = context.computeOnClient(client -> frames.stream().sorted().toList());
		double fonts = context.computeOnClient(MenuChecks::loadFonts);
		Files.writeString(GAME.resolve("menu.json"), new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("frames", sorted.size(),
				"frameMs", sorted.get(sorted.size() / 2), "slowestFrameMs", sorted.get(sorted.size() - 1), "fontsMs", fonts)));
	}

	private static double loadFonts(Minecraft client) throws IOException {
		long start = System.nanoTime();
		for (String file : List.of("medium", "medium", "semibold", "semibold", "icons", "icons")) {
			for (int scale = 2; scale <= 8; scale++) {
				TrueTypeGlyphProviderDefinition font = new TrueTypeGlyphProviderDefinition(Identifier.fromNamespaceAndPath("livemods", file + ".ttf"), 8, scale,
						TrueTypeGlyphProviderDefinition.Shift.NONE, "");
				try (GlyphProvider letters = font.unpack().left().orElseThrow().load(client.getResourceManager())) {
					letters.getSupportedGlyphs().forEach(letters::getGlyph);
				}
			}
		}
		return (System.nanoTime() - start) / 1e6;
	}
}
