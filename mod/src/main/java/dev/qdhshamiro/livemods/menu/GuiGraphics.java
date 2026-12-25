package dev.qdhshamiro.livemods.menu;

//? if <1.20 {
/*import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

// The game has had one of its own since 1.20. This one has only what the menu draws with, under the same names.
final class GuiGraphics {
	private final PoseStack poses;

	GuiGraphics(PoseStack poses) {
		this.poses = poses;
	}

	PoseStack pose() {
		return poses;
	}

	void fill(int left, int top, int right, int bottom, int color) {
		GuiComponent.fill(poses, left, top, right, bottom, color);
	}

	void setColor(float red, float green, float blue, float alpha) {
		RenderSystem.setShaderColor(red, green, blue, alpha);
	}

	void blit(ResourceLocation id, int x, int y, int width, int height, float u, float v, int partWidth, int partHeight, int wholeWidth, int wholeHeight) {
		RenderSystem.setShaderTexture(0, id);
		GuiComponent.blit(poses, x, y, width, height, u, v, partWidth, partHeight, wholeWidth, wholeHeight);
	}

	// without shadow, which is all the menu asks for
	void drawString(Font font, Component text, int x, int y, int color, boolean shadow) {
		if (shadow) font.drawShadow(poses, text, x, y, color);
		else font.draw(poses, text, x, y, color);
	}

	void enableScissor(int left, int top, int right, int bottom) {
		GuiComponent.enableScissor(left, top, right, bottom);
	}

	void disableScissor() {
		GuiComponent.disableScissor();
	}
}
*///?}
