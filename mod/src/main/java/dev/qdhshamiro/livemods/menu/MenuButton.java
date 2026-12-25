package dev.qdhshamiro.livemods.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import dev.qdhshamiro.livemods.engine.menu.Font;
import dev.qdhshamiro.livemods.engine.menu.Menu;

/** Opens the menu. Looks like the buttons of the game around it. */
final class MenuButton extends Button {
	static final int SIZE = 20;
	private static final Component NAME = Component.literal("LiveMods");

	MenuButton(int x, int y) {
		super(x, y, SIZE, SIZE, NAME, button -> Entrances.open(), DEFAULT_NARRATION);
		setTooltip(Tooltip.create(NAME));
	}

	@Override
	//? if <1.21.11 {
	/*public void renderString(GuiGraphics graphics, net.minecraft.client.gui.Font font, int color) {
	*///?} else if <26.4 {
	protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
	//?} else {
	/*protected void renderContents(GuiGraphics graphics) {
	*///?}
		//? if >=1.21.11
		renderDefaultSprite(graphics);
		Minecraft client = Minecraft.getInstance();
		int scale = Math.max(2, Math.min(8, (int) client.getWindow().getGuiScale()));
		Component icon = GameCanvas.component(Font.BIG_ICON, scale, Menu.LOGO);
		graphics.drawString(client.font, icon, getX() + (SIZE - client.font.width(icon)) / 2, getY() + (SIZE + Font.BIG_ICON.size) / 2 - 7, 0xFFFFFFFF, false);
	}
}
