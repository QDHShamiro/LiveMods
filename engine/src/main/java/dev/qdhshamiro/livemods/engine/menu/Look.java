package dev.qdhshamiro.livemods.engine.menu;

import java.awt.Color;

/** Colors and measures that belong together. */
final class Look {
	static final int SHADE = 0x90000000;
	static final int PANEL = 0xFA14161A;
	static final int RAIL = 0xFF101215;
	static final int CARD = 0xFF1D2025;
	static final int CARD_HOVER = 0xFF262A31;
	static final int FIELD = 0xFF0E1013;
	static final int LINE = 0xFF2D3139;
	static final int TEXT = 0xFFECEEF2;
	static final int MUTED = 0xFF979DA9;
	static final int FAINT = 0xFF666C78;
	static final int GREEN = 0xFF43D17F;
	static final int GREEN_DARK = 0xFF0C2415;
	static final int AMBER = 0xFFF0B44C;
	static final int RED = 0xFFF26D6D;
	static final int BLUE = 0xFF6CA8FF;
	static final int KNOB = 0xFFF6F7F9;
	static final int TRACK = 0xFF3A3F49;

	static final float GAP = 6;
	static final float RADIUS = 5;
	static final float ROW = 18;

	private Look() {
	}

	/** @param part from 0 (first color) to 1 (second one) */
	static int mix(int first, int second, float part) {
		int color = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			int from = first >>> shift & 0xff;
			int to = second >>> shift & 0xff;
			color |= Math.round(from + (to - from) * part) << shift;
		}
		return color;
	}

	static int fade(int color, float alpha) {
		return Math.round((color >>> 24) * alpha) << 24 | color & 0xffffff;
	}

	/** Always the same calm color for the same name. */
	static int ofName(String name) {
		return Color.HSBtoRGB(Math.floorMod(name.hashCode() * 31, 360) / 360f, 0.42f, 0.46f);
	}
}
