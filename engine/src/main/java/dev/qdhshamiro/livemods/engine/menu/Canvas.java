package dev.qdhshamiro.livemods.engine.menu;

import dev.qdhshamiro.livemods.engine.picture.Picture;

/** What the menu needs from the game to draw itself. All places are in units, colors are ARGB. */
public interface Canvas {
	float width();

	float height();

	/** Pixels of the screen in one unit. */
	int scale();

	/** @param radius of the corners */
	void box(float x, float y, float width, float height, float radius, int color);

	/** @param baseline where the letters stand */
	void text(Font font, String text, float x, float baseline, int color);

	float textWidth(Font font, String text);

	/** @param alpha from 0 to 1 */
	void picture(Picture picture, float x, float y, float width, float height, float alpha);

	/** Nothing outside of this shows until {@link #unclip()}. Inside of another one only what both allow shows. */
	void clip(float x, float y, float width, float height);

	void unclip();
}
