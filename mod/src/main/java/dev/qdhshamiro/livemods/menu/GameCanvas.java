package dev.qdhshamiro.livemods.menu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import dev.qdhshamiro.livemods.engine.menu.Canvas;
import dev.qdhshamiro.livemods.engine.menu.Font;
import dev.qdhshamiro.livemods.engine.picture.Picture;

/** Draws the menu exactly on the pixels of the screen, no matter how large the player likes the rest of the game. */
final class GameCanvas implements Canvas {
	/** The menu always has at least this much room, in units. */
	private static final int LEAST_WIDTH = 720;
	private static final int LEAST_HEIGHT = 405;
	/** {@code scripts/fonts.py} makes letters for these. */
	private static final int LEAST_SCALE = 2;
	private static final int MOST_SCALE = 8;
	/** Where the game puts the baseline, below the top of a line. */
	private static final int BASELINE = 7;
	private static final int MOST_TEXTS = 4000;
	/** Frames a picture stays without being drawn. */
	private static final int PATIENCE = 600;

	private record Words(Font font, String text) {
	}

	/** @param width in units */
	private record Line(Component text, float width) {
	}

	private static final class Drawn {
		private final Identifier id;
		private long frame;

		private Drawn(Identifier id) {
			this.id = id;
		}
	}

	private final Minecraft client = Minecraft.getInstance();
	private final Map<Words, Line> lines = new HashMap<>();
	private final Map<Picture, Drawn> pictures = new IdentityHashMap<>();
	/** By the radius in half pixels. */
	private final Set<Integer> corners = new HashSet<>();
	private GuiGraphics graphics;
	private int scale = LEAST_SCALE;
	private long frame;
	private long named;

	/** Everything until {@link #end()} goes to these graphics. */
	void begin(GuiGraphics to) {
		graphics = to;
		frame++;
		int now = scaleOf(client.getWindow());
		if (now != scale || lines.size() > MOST_TEXTS) lines.clear();
		scale = now;
		pictures.values().removeIf(drawn -> {
			if (frame - drawn.frame < PATIENCE) return false;
			client.getTextureManager().release(drawn.id);
			return true;
		});
		float pixel = 1f / client.getWindow().getGuiScale();
		graphics.pose().pushMatrix();
		graphics.pose().scale(pixel, pixel);
	}

	void end() {
		graphics.pose().popMatrix();
		graphics = null;
	}

	/** Gives back what lies on the graphics card. The next frame makes it again. */
	void close() {
		pictures.values().forEach(drawn -> client.getTextureManager().release(drawn.id));
		pictures.clear();
		corners.forEach(radius -> client.getTextureManager().release(corner(radius)));
		corners.clear();
		lines.clear();
	}

	private static int scaleOf(Window window) {
		int fits = Math.min(window.getWidth() / LEAST_WIDTH, window.getHeight() / LEAST_HEIGHT);
		return Math.clamp(fits, LEAST_SCALE, MOST_SCALE);
	}

	/** @param x a place in the window, as the system counts it */
	static float unitsX(Window window, double x) {
		return (float) (x * window.getWidth() / window.getScreenWidth() / scaleOf(window));
	}

	static float unitsY(Window window, double y) {
		return (float) (y * window.getHeight() / window.getScreenHeight() / scaleOf(window));
	}

	@Override
	public float width() {
		return (float) client.getWindow().getWidth() / scale;
	}

	@Override
	public float height() {
		return (float) client.getWindow().getHeight() / scale;
	}

	@Override
	public int scale() {
		return scale;
	}

	private int pixels(float units) {
		return Math.round(units * scale);
	}

	@Override
	public void box(float x, float y, float width, float height, float radius, int color) {
		int left = pixels(x);
		int top = pixels(y);
		int right = pixels(x + width);
		int bottom = pixels(y + height);
		int shorter = Math.min(right - left, bottom - top);
		if (shorter <= 0 || color >>> 24 == 0) return;
		int halves = Math.min(Math.round(radius * scale * 2), shorter);
		int size = Math.min((halves + 1) / 2, shorter / 2);
		if (size == 0) {
			graphics.fill(left, top, right, bottom, color);
			return;
		}
		// nothing may lie on top of each other, it would show where the color lets something through
		graphics.fill(left + size, top, right - size, top + size, color);
		graphics.fill(left, top + size, right, bottom - size, color);
		graphics.fill(left + size, bottom - size, right - size, bottom, color);
		Identifier corner = corner(halves);
		if (corners.add(halves)) client.getTextureManager().register(corner, circle(halves));
		int side = halves + 1 & ~1;
		corner(corner, left, top, 0, 0, size, side, color);
		corner(corner, right - size, top, side - size, 0, size, side, color);
		corner(corner, left, bottom - size, 0, side - size, size, side, color);
		corner(corner, right - size, bottom - size, side - size, side - size, size, side, color);
	}

	private void corner(Identifier circle, int x, int y, int u, int v, int size, int side, int color) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, circle, x, y, u, v, size, size, size, size, side, side, color);
	}

	private static Identifier corner(int halves) {
		return id("menu/corner_" + halves);
	}

	/** Four corners of a box, together they look like a circle. */
	private static DynamicTexture circle(int halves) {
		int half = (halves + 1) / 2;
		NativeImage image = new NativeImage(half * 2, half * 2, false);
		for (int y = 0; y < half; y++) {
			for (int x = 0; x < half; x++) {
				int color = Math.round(covered(x, y, halves / 2f) * 255) << 24 | 0xFFFFFF;
				int mirroredX = half * 2 - 1 - x;
				int mirroredY = half * 2 - 1 - y;
				image.setPixel(x, y, color);
				image.setPixel(mirroredX, y, color);
				image.setPixel(x, mirroredY, color);
				image.setPixel(mirroredX, mirroredY, color);
			}
		}
		return new DynamicTexture(() -> "LiveMods corner " + halves, image);
	}

	/** How much of a pixel a circle covers that touches the left and the top edge. */
	private static float covered(int x, int y, float radius) {
		int hits = 0;
		int steps = 8;
		for (int i = 0; i < steps * steps; i++) {
			float dx = radius - x - (i % steps + 0.5f) / steps;
			float dy = radius - y - (i / steps + 0.5f) / steps;
			if (dx <= 0 || dy <= 0 || dx * dx + dy * dy <= radius * radius) hits++;
		}
		return (float) hits / (steps * steps);
	}

	@Override
	public void text(Font font, String text, float x, float baseline, int color) {
		if (color >>> 24 == 0) return;
		graphics.pose().pushMatrix();
		graphics.pose().translate(pixels(x), pixels(baseline));
		graphics.pose().scale(scale, scale);
		graphics.drawString(client.font, line(font, text).text(), 0, -BASELINE, color, false);
		graphics.pose().popMatrix();
	}

	@Override
	public float textWidth(Font font, String text) {
		return line(font, text).width();
	}

	private Line line(Font font, String text) {
		return lines.computeIfAbsent(new Words(font, text), words -> {
			Component line = component(font, scale, text);
			return new Line(line, client.font.getSplitter().stringWidth(line));
		});
	}

	/** Letters the menu does not have, for example Chinese ones, come from the font of the game. */
	static Component component(Font font, int scale, String text) {
		Style ours = Style.EMPTY.withFont(new FontDescription.Resource(id(font.file + "_" + scale)));
		List<Component> parts = new ArrayList<>();
		for (Font.Run run : font.runs(text)) parts.add(Component.literal(run.text()).withStyle(run.ours() ? ours : Style.EMPTY));
		return parts.size() == 1 ? parts.get(0) : parts.stream().reduce(Component.empty(), (all, part) -> all.copy().append(part));
	}

	@Override
	public void picture(Picture picture, float x, float y, float width, float height, float alpha) {
		int left = pixels(x);
		int top = pixels(y);
		Drawn drawn = pictures.computeIfAbsent(picture, this::upload);
		drawn.frame = frame;
		graphics.blit(RenderPipelines.GUI_TEXTURED, drawn.id, left, top, 0, 0, pixels(x + width) - left, pixels(y + height) - top,
				picture.width(), picture.height(), picture.width(), picture.height(), Math.round(alpha * 255) << 24 | 0xFFFFFF);
	}

	private Drawn upload(Picture picture) {
		NativeImage image = new NativeImage(picture.width(), picture.height(), false);
		for (int y = 0; y < picture.height(); y++) {
			for (int x = 0; x < picture.width(); x++) image.setPixel(x, y, picture.argb()[y * picture.width() + x]);
		}
		Drawn drawn = new Drawn(id("menu/picture_" + named++));
		client.getTextureManager().register(drawn.id, new DynamicTexture(drawn.id::toString, image));
		return drawn;
	}

	@Override
	public void clip(float x, float y, float width, float height) {
		// the game only knows its own large pixels here, so rather a bit too much than too little
		double large = client.getWindow().getGuiScale();
		graphics.pose().pushMatrix();
		graphics.pose().identity();
		graphics.enableScissor((int) Math.floor(pixels(x) / large), (int) Math.floor(pixels(y) / large),
				(int) Math.ceil(pixels(x + width) / large), (int) Math.ceil(pixels(y + height) / large));
		graphics.pose().popMatrix();
	}

	@Override
	public void unclip() {
		graphics.disableScissor();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("livemods", path);
	}
}
