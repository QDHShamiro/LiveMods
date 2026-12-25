package dev.qdhshamiro.livemods.menu;

//? if <1.20
//import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
//? if >=1.20
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
//? if >=1.19.3
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
//? if <1.19.4
//import net.minecraft.network.chat.MutableComponent;

import dev.qdhshamiro.livemods.engine.menu.Font;
import dev.qdhshamiro.livemods.engine.menu.Menu;

/** Opens the menu. Looks like the buttons of the game around it. */
final class MenuButton extends Button {
	static final int SIZE = 20;
	private static final Component NAME = Component.literal("LiveMods");

	MenuButton(int x, int y) {
		//? if >=1.19.4 {
		super(x, y, SIZE, SIZE, NAME, button -> Entrances.open(), DEFAULT_NARRATION);
		setTooltip(Tooltip.create(NAME));
		//?} else if >=1.19.3 {
		/*super(x, y, SIZE, SIZE, Component.empty(), button -> Entrances.open(), DEFAULT_NARRATION);
		setTooltip(Tooltip.create(NAME));
		*///?} else {
		/*super(x, y, SIZE, SIZE, Component.empty(), button -> Entrances.open(),
				(button, poses, mouseX, mouseY) -> Minecraft.getInstance().screen.renderTooltip(poses, NAME, mouseX, mouseY));
		*///?}
	}

	//? if <1.19.4 {
	/*// The game would write its message on top of the logo, so it has none. The narrator still needs the name.
	@Override
	protected MutableComponent createNarrationMessage() {
		return wrapDefaultNarrationMessage(NAME);
	}
	*///?}

	@Override
	//? if <1.19.4 {
	/*public void renderButton(PoseStack poses, int mouseX, int mouseY, float partial) {
		super.renderButton(poses, mouseX, mouseY, partial);
		GuiGraphics graphics = new GuiGraphics(poses);
	*///?} else if <1.20 {
	/*public void renderString(PoseStack poses, net.minecraft.client.gui.Font font, int color) {
		GuiGraphics graphics = new GuiGraphics(poses);
	*///?} else if <1.21.11 {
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
		//? if >=1.19.3 {
		int left = getX();
		int top = getY();
		//?} else {
		/*int left = x;
		int top = y;
		*///?}
		graphics.drawString(client.font, icon, left + (SIZE - client.font.width(icon)) / 2, top + (SIZE + Font.BIG_ICON.size) / 2 - 7, 0xFFFFFFFF, false);
	}
}
