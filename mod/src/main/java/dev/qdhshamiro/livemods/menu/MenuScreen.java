package dev.qdhshamiro.livemods.menu;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.menu.Input.Key;
import dev.qdhshamiro.livemods.engine.menu.Menu;

/** Shows the menu in the game and tells it what the player does. */
public final class MenuScreen extends Screen {
	private final Screen parent;
	private final Menu menu = LiveMods.menu();
	private final GameCanvas canvas = new GameCanvas();
	private boolean isClosing;

	/** @param parent comes back afterwards, null for the game itself */
	public MenuScreen(Screen parent) {
		super(Component.literal("LiveMods"));
		this.parent = parent;
	}

	@Override
	public void added() {
		super.added();
		isClosing = false;
		menu.opened();
	}

	@Override
	public void removed() {
		menu.closed();
		canvas.close();
		super.removed();
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
		Window window = minecraft.getWindow();
		canvas.begin(graphics);
		boolean stays;
		try {
			stays = menu.frame(canvas, GameCanvas.unitsX(window, minecraft.mouseHandler.xpos()), GameCanvas.unitsY(window, minecraft.mouseHandler.ypos()));
		} finally {
			canvas.end();
		}
		if (stays || isClosing) return;
		isClosing = true;
		minecraft.schedule(() -> {
			if (minecraft.screen == this) onClose();
		});
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
		if (minecraft.level == null) renderPanorama(graphics, partial);
		renderBlurredBackground(graphics);
		minecraft.gui.renderDeferredSubtitles();
	}

	/** Minecraft counts in its own large pixels. */
	private float x(MouseButtonEvent event) {
		Window window = minecraft.getWindow();
		return GameCanvas.unitsX(window, event.x() * window.getScreenWidth() / window.getGuiScaledWidth());
	}

	private float y(MouseButtonEvent event) {
		Window window = minecraft.getWindow();
		return GameCanvas.unitsY(window, event.y() * window.getScreenHeight() / window.getGuiScaledHeight());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDouble) {
		menu.input().press(x(event), y(event), event.button());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		menu.input().release(event.button());
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double steps) {
		menu.input().scroll((float) steps);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (!event.isAllowedChatCharacter()) return false;
		menu.input().type(event.codepointAsString());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!menu.isTyping() && Entrances.isKey(event)) {
			onClose();
			return true;
		}
		Key key = keyOf(event);
		if (key == null) return false;
		menu.input().key(key, event.hasShiftDown(), event.hasControlDownWithQuirk());
		return true;
	}

	private static Key keyOf(KeyEvent event) {
		return switch (event.key()) {
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> Key.ENTER;
			case GLFW.GLFW_KEY_ESCAPE -> Key.ESCAPE;
			case GLFW.GLFW_KEY_TAB -> Key.TAB;
			case GLFW.GLFW_KEY_BACKSPACE -> Key.BACKSPACE;
			case GLFW.GLFW_KEY_DELETE -> Key.DELETE;
			case GLFW.GLFW_KEY_LEFT -> Key.LEFT;
			case GLFW.GLFW_KEY_RIGHT -> Key.RIGHT;
			case GLFW.GLFW_KEY_UP -> Key.UP;
			case GLFW.GLFW_KEY_DOWN -> Key.DOWN;
			case GLFW.GLFW_KEY_HOME -> Key.HOME;
			case GLFW.GLFW_KEY_END -> Key.END;
			case GLFW.GLFW_KEY_PAGE_UP -> Key.PAGE_UP;
			case GLFW.GLFW_KEY_PAGE_DOWN -> Key.PAGE_DOWN;
			default -> event.hasControlDownWithQuirk() && !event.hasAltDown() ? shortcut(event) : null;
		};
	}

	/** By what is printed on the key: Z and Y trade places on a German keyboard. */
	private static Key shortcut(KeyEvent event) {
		String label = GLFW.glfwGetKeyName(event.key(), event.scancode());
		return switch (label == null ? Character.toString(event.key()).toLowerCase(Locale.ROOT) : label) {
			case "v" -> Key.PASTE;
			case "z" -> Key.UNDO;
			case "f" -> Key.FIND;
			default -> null;
		};
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		menu.drop(files);
	}
}
