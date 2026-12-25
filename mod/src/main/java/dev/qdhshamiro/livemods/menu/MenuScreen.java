package dev.qdhshamiro.livemods.menu;

import java.nio.file.Path;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

//? if >=1.20
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.9 {
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.network.chat.Component;

//? if <26.3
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

	//? if <1.19.4 {
	/*private boolean isShown;

	// The game tells a screen that it is there only since 1.19.4. It calls this then, and on every change of size.
	@Override
	protected void init() {
		if (isShown) return;
		isShown = true;
		isClosing = false;
		menu.opened();
	}
	*///?} else {
	@Override
	public void added() {
		super.added();
		isClosing = false;
		menu.opened();
	}
	//?}

	@Override
	public void removed() {
		menu.closed();
		canvas.close();
		super.removed();
		//? if <1.19.4
		//isShown = false;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	//? if <1.20 {
	/*public void render(com.mojang.blaze3d.vertex.PoseStack poses, int mouseX, int mouseY, float partial) {
		GuiGraphics graphics = new GuiGraphics(poses);
	*///?} else if <26.4 {
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
	//?} else {
	/*public void render(GuiGraphics graphics) {
	*///?}
		Window window = minecraft.getWindow();
		//? if <1.20
		//renderBackground(poses);
		//? else if <1.20.2
		//renderBackground(graphics);
		//? else if <1.21.6
		//renderBackground(graphics, mouseX, mouseY, partial);
		//? if >=1.21.5 {
		float pointerX = x(minecraft.mouseHandler.getScaledXPos(window));
		float pointerY = y(minecraft.mouseHandler.getScaledYPos(window));
		//?} else {
		/*float pointerX = GameCanvas.unitsX(window, minecraft.mouseHandler.xpos());
		float pointerY = GameCanvas.unitsY(window, minecraft.mouseHandler.ypos());
		*///?}
		canvas.begin(graphics);
		boolean stays;
		try {
			stays = menu.frame(canvas, pointerX, pointerY);
		} finally {
			canvas.end();
		}
		if (stays || isClosing) return;
		isClosing = true;
		minecraft.schedule(() -> {
			if (minecraft.screen == this) onClose();
		});
	}

	//? if >=1.20.5 {
	@Override
	//? if <26.4 {
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
		if (minecraft.level == null) renderPanorama(graphics, partial);
	//?} else {
	/*public void renderBackground(GuiGraphics graphics) {
		if (minecraft.level == null) renderPanorama(graphics);
	*///?}
		//? if <1.21 {
		/*renderTransparentBackground(graphics);
		*///?} else if <1.21.2 {
		/*renderBlurredBackground(partial);
		*///?} else if <1.21.6 {
		/*renderBlurredBackground();
		*///?} else {
		renderBlurredBackground(graphics);
		//?}
		//? if >=1.21.9 <26.1 {
		minecraft.gui.renderDeferredSubtitles();
		//?} else if >=26.1 <26.2 {
		/*minecraft.gui.extractDeferredSubtitles();
		*///?} else if >=26.2 {
		/*minecraft.gui.hud.extractDeferredSubtitles();
		*///?}
	}
	//?}

	/** Minecraft counts in its own large pixels. */
	private float x(double large) {
		Window window = minecraft.getWindow();
		return GameCanvas.unitsX(window, large * window.getScreenWidth() / window.getGuiScaledWidth());
	}

	private float y(double large) {
		Window window = minecraft.getWindow();
		return GameCanvas.unitsY(window, large * window.getScreenHeight() / window.getGuiScaledHeight());
	}

	/** The game counts them differently since 26.3. */
	private static int button(int button) {
		return switch (button) {
			case InputConstants.MOUSE_BUTTON_LEFT -> 0;
			case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
			default -> 2;
		};
	}

	@Override
	//? if >=1.21.9 {
	public boolean mouseClicked(MouseButtonEvent event, boolean isDouble) {
		menu.input().press(x(event.x()), y(event.y()), button(event.button()));
	//?} else {
	/*public boolean mouseClicked(double x, double y, int button) {
		menu.input().press(x(x), y(y), button(button));
	*///?}
		return true;
	}

	@Override
	//? if >=1.21.9 {
	public boolean mouseReleased(MouseButtonEvent event) {
		menu.input().release(button(event.button()));
	//?} else {
	/*public boolean mouseReleased(double x, double y, int button) {
		menu.input().release(button(button));
	*///?}
		return true;
	}

	@Override
	//? if >=1.20.2
	public boolean mouseScrolled(double x, double y, double sideways, double steps) {
	//? else
	//public boolean mouseScrolled(double x, double y, double steps) {
		menu.input().scroll((float) steps);
		return true;
	}

	@Override
	//? if >=1.21.9 {
	public boolean charTyped(CharacterEvent event) {
		if (!event.isAllowedChatCharacter()) return false;
		menu.input().type(event.codepointAsString());
	//?} else {
	/*public boolean charTyped(char letter, int modifiers) {
		if (letter < ' ' || letter == 127 || letter == 167) return false;
		menu.input().type(String.valueOf(letter));
	*///?}
		return true;
	}

	@Override
	//? if >=1.21.9 {
	public boolean keyPressed(KeyEvent event) {
	//?} else {
	/*public boolean keyPressed(int code, int scancode, int modifiers) {
		KeyEvent event = new KeyEvent(code, scancode);
	*///?}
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
			case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> Key.ENTER;
			case InputConstants.KEY_ESCAPE -> Key.ESCAPE;
			case InputConstants.KEY_TAB -> Key.TAB;
			case InputConstants.KEY_BACKSPACE -> Key.BACKSPACE;
			case InputConstants.KEY_DELETE -> Key.DELETE;
			case InputConstants.KEY_LEFT -> Key.LEFT;
			case InputConstants.KEY_RIGHT -> Key.RIGHT;
			case InputConstants.KEY_UP -> Key.UP;
			case InputConstants.KEY_DOWN -> Key.DOWN;
			case InputConstants.KEY_HOME -> Key.HOME;
			case InputConstants.KEY_END -> Key.END;
			case InputConstants.KEY_PAGEUP -> Key.PAGE_UP;
			case InputConstants.KEY_PAGEDOWN -> Key.PAGE_DOWN;
			default -> event.hasControlDownWithQuirk() && !event.hasAltDown() ? shortcut(event) : null;
		};
	}

	/** By what is printed on the key: Z and Y trade places on a German keyboard. */
	private static Key shortcut(KeyEvent event) {
		//? if <26.3 {
		String label = GLFW.glfwGetKeyName(event.key(), event.scancode());
		int letter = label == null ? event.key() : label.charAt(0);
		//?} else {
		/*int letter = event.shortcutKey();
		*///?}
		return switch (Character.toLowerCase(letter)) {
			case 'v' -> Key.PASTE;
			case 'z' -> Key.UNDO;
			case 'f' -> Key.FIND;
			default -> null;
		};
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		menu.drop(files);
	}
}
