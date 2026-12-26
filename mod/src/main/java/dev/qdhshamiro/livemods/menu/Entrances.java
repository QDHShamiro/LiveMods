package dev.qdhshamiro.livemods.menu;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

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
//? if >=1.21.9
import net.minecraft.client.input.KeyEvent;
//? if >=1.21.9
import net.minecraft.resources.Identifier;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.menu.Menu;
import dev.qdhshamiro.livemods.restart.GameRestart;

/** The ways into the menu: a key, a button on two screens of the game and files dropped onto them. */
public final class Entrances {
	//? if >=1.21.9
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("livemods", "livemods"));
	//? else
	//private static final String CATEGORY = "key.category.livemods.livemods";
	private static final KeyMapping KEY = new KeyMapping("key.livemods.open", InputConstants.KEY_F12, CATEGORY);
	private static final KeyMapping SWITCH = new KeyMapping("key.livemods.switch", InputConstants.KEY_F9, CATEGORY);
	/** Narrower ones share their row with others. */
	private static final int WIDE = 90;
	private static final int GAP = 4;

	private Entrances() {
	}

	public static void register() {
		KeyBindingHelper.registerKeyBinding(KEY);
		KeyBindingHelper.registerKeyBinding(SWITCH);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean pressed = false;
			while (KEY.consumeClick()) pressed = true;
			if (pressed && client.screen == null) open();
			boolean isSwitching = false;
			while (SWITCH.consumeClick()) isSwitching = true;
			if (isSwitching && client.screen == null && GameRestart.hasNext()) GameRestart.now();
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!isEntrance(screen)) return;
			//? if >=1.21.9 {
			ScreenKeyboardEvents.afterKeyPress(screen).register((on, event) -> {
				if (isKey(event)) open();
			});
			//?} else {
			/*ScreenKeyboardEvents.afterKeyPress(screen).register((on, code, scancode, modifiers) -> {
				if (KEY.matches(code, scancode)) open();
			});
			*///?}
			addButton(Screens.getButtons(screen));
		});
	}

	/** @return how the player calls the key for the next game, empty if there is none */
	public static String switchKey() {
		return SWITCH.isUnbound() ? "" : SWITCH.getTranslatedKeyMessage().getString();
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
		//? if >=1.21.9
		return KEY.matches(event);
		//? else
		//return KEY.matches(event.key(), event.scancode());
	}

	private static boolean isEntrance(Screen screen) {
		//? if >=1.20.5
		return screen instanceof TitleScreen || screen instanceof PauseScreen pause && pause.showsPauseMenu();
		//? else
		//return screen instanceof TitleScreen || screen instanceof PauseScreen;
	}

	private static int left(AbstractWidget widget) {
		//? if >=1.19.3
		return widget.getX();
		//? else
		//return widget.x;
	}

	private static int top(AbstractWidget widget) {
		//? if >=1.19.3
		return widget.getY();
		//? else
		//return widget.y;
	}

	/** At the end of the last row. Other mods move the rows around, so their places are not known before. */
	private static void addButton(List<AbstractWidget> widgets) {
		widgets.stream().filter(widget -> widget.visible && widget.getHeight() == MenuButton.SIZE && widget.getWidth() > WIDE)
				.max(Comparator.comparingInt(Entrances::top)).ifPresent(last -> {
					int right = widgets.stream().filter(widget -> widget.visible && top(widget) < top(last) + last.getHeight() && top(widget) + widget.getHeight() > top(last))
							.mapToInt(widget -> left(widget) + widget.getWidth()).max().orElseThrow();
					widgets.add(new MenuButton(right + GAP, top(last)));
				});
	}
}
