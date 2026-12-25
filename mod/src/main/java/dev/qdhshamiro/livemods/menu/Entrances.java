package dev.qdhshamiro.livemods.menu;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;

import org.lwjgl.glfw.GLFW;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.menu.Menu;

/** The ways into the menu: a key, a button on two screens of the game and files dropped onto them. */
public final class Entrances {
	private static final KeyMapping KEY = new KeyMapping("key.livemods.open", GLFW.GLFW_KEY_F12,
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath("livemods", "livemods")));
	/** Narrower ones share their row with others. */
	private static final int WIDE = 90;
	private static final int GAP = 4;

	private Entrances() {
	}

	public static void register() {
		KeyBindingHelper.registerKeyBinding(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean pressed = false;
			while (KEY.consumeClick()) pressed = true;
			if (pressed && client.screen == null) open();
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!isEntrance(screen)) return;
			ScreenKeyboardEvents.afterKeyPress(screen).register((on, event) -> {
				if (isKey(event)) open();
			});
			addButton(Screens.getButtons(screen));
		});
	}

	public static void open() {
		Minecraft client = Minecraft.getInstance();
		if (!(client.screen instanceof MenuScreen)) client.setScreen(new MenuScreen(client.screen));
	}

	/** @return false if the files are for somebody else */
	public static boolean drop(Screen screen, List<Path> files) {
		if (!isEntrance(screen) || files.stream().noneMatch(Menu::isKnown)) return false;
		open();
		LiveMods.menu().drop(files);
		return true;
	}

	static boolean isKey(KeyEvent event) {
		return KEY.matches(event);
	}

	private static boolean isEntrance(Screen screen) {
		return screen instanceof TitleScreen || screen instanceof PauseScreen pause && pause.showsPauseMenu();
	}

	/** At the end of the last row. Other mods move the rows around, so their places are not known before. */
	private static void addButton(List<AbstractWidget> widgets) {
		widgets.stream().filter(widget -> widget.visible && widget.getHeight() == MenuButton.SIZE && widget.getWidth() > WIDE)
				.max(Comparator.comparingInt(AbstractWidget::getY)).ifPresent(last -> {
					int right = widgets.stream().filter(widget -> widget.visible && widget.getY() < last.getBottom() && widget.getBottom() > last.getY())
							.mapToInt(AbstractWidget::getRight).max().orElseThrow();
					widgets.add(new MenuButton(right + GAP, last.getY()));
				});
	}
}
