package dev.qdhshamiro.livemods.engine.menu;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import dev.qdhshamiro.livemods.engine.picture.Picture;

/** Draws the menu into a picture, without a game. */
final class ImageCanvas implements Canvas {
	private static final Map<Font, java.awt.Font> FONTS = new EnumMap<>(Font.class);

	/** Something the player can read, with the place of its first letter in units. */
	record Text(String text, float x, float y) {
	}

	final BufferedImage image;
	final List<Text> texts = new ArrayList<>();
	private final Graphics2D graphics;
	private final int scale;
	private final Deque<Shape> clips = new ArrayDeque<>();

	static {
		try {
			for (Font font : Font.values()) {
				String file = font == Font.ICON || font == Font.BIG_ICON ? "icons" : font == Font.SMALL || font == Font.BODY ? "medium" : "semibold";
				try (InputStream in = Font.class.getResourceAsStream("/assets/livemods/font/" + file + ".ttf")) {
					FONTS.put(font, java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, in));
				}
			}
		} catch (IOException | FontFormatException e) {
			throw new IllegalStateException(e);
		}
	}

	static boolean has(Font font, int letter) {
		return FONTS.get(font).canDisplay(letter);
	}

	ImageCanvas(int width, int height, int scale) {
		this.scale = scale;
		image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		graphics = image.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		graphics.setColor(new Color(0x6E9BC8));
		graphics.fillRect(0, 0, width, height / 2);
		graphics.setColor(new Color(0x5B8A45));
		graphics.fillRect(0, height / 2, width, height / 2);
	}

	@Override
	public float width() {
		return image.getWidth() / (float) scale;
	}

	@Override
	public float height() {
		return image.getHeight() / (float) scale;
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
		if (width < 0 || height < 0) throw new IllegalArgumentException(width + " x " + height);
		graphics.setColor(new Color(color, true));
		float left = pixels(x);
		float top = pixels(y);
		graphics.fill(new RoundRectangle2D.Float(left, top, pixels(x + width) - left, pixels(y + height) - top, 2 * radius * scale, 2 * radius * scale));
	}

	private java.awt.Font sized(Font font) {
		return FONTS.get(font).deriveFont((float) font.size * scale);
	}

	@Override
	public void text(Font font, String text, float x, float baseline, int color) {
		if (graphics.getClip() == null || graphics.getClip().contains(pixels(x) + 1, pixels(baseline) - 2)) texts.add(new Text(text, x, baseline));
		graphics.setFont(sized(font));
		graphics.setColor(new Color(color, true));
		graphics.drawString(text, pixels(x), pixels(baseline));
	}

	@Override
	public float textWidth(Font font, String text) {
		FontMetrics metrics = graphics.getFontMetrics(sized(font));
		return metrics.stringWidth(text) / (float) scale;
	}

	@Override
	public void picture(Picture picture, float x, float y, float width, float height, float alpha) {
		BufferedImage pixels = new BufferedImage(picture.width(), picture.height(), BufferedImage.TYPE_INT_ARGB);
		pixels.setRGB(0, 0, picture.width(), picture.height(), picture.argb(), 0, picture.width());
		graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
		graphics.drawImage(pixels, pixels(x), pixels(y), pixels(width), pixels(height), null);
		graphics.setComposite(AlphaComposite.SrcOver);
	}

	@Override
	public void clip(float x, float y, float width, float height) {
		clips.push(graphics.getClip() == null ? new Rectangle2D.Float(0, 0, image.getWidth(), image.getHeight()) : graphics.getClip());
		graphics.clip(new Rectangle2D.Float(pixels(x), pixels(y), pixels(width), pixels(height)));
	}

	@Override
	public void unclip() {
		graphics.setClip(clips.pop());
	}

	/** Every list has to give back the room it took. */
	void end() {
		if (!clips.isEmpty()) throw new IllegalStateException(clips.size() + " clips left");
		graphics.dispose();
	}
}
