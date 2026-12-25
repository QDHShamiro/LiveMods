package dev.qdhshamiro.livemods.engine.menu;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.qdhshamiro.livemods.engine.picture.Picture;

/** Pictures of mods and projects. They load in the background, a tile with a letter is there until then. */
final class Icons {
	private static final int MOST = 400;
	private static final int AT_ONCE = 4;

	/** Gets the file, null if there is no picture. */
	interface Loader {
		byte[] load() throws IOException;
	}

	private static final class Slot {
		private Picture picture;
	}

	private record Wish(Slot slot, int pixels, float round, Loader loader) {
	}

	private final Desk desk;
	private final Map<String, Slot> slots = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Slot> eldest) {
			return size() > MOST;
		}
	};
	private final Deque<Wish> wishes = new ArrayDeque<>();
	private int running;

	Icons(Desk desk) {
		this.desk = desk;
	}

	/** @param key the same for the same picture */
	void draw(Ui ui, String key, String name, float x, float y, float size, float alpha, Loader loader) {
		int pixels = Math.round(size * ui.canvas().scale());
		Slot slot = slots.computeIfAbsent(key + "@" + pixels, none -> {
			Slot fresh = new Slot();
			wishes.push(new Wish(fresh, pixels, size * 0.18f * ui.canvas().scale(), loader));
			return fresh;
		});
		load();
		if (slot.picture != null) {
			ui.canvas().picture(slot.picture, x, y, size, size, alpha);
			return;
		}
		ui.canvas().box(x, y, size, size, size * 0.18f, Look.fade(Look.ofName(name), alpha));
		String letter = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
		ui.text(Font.TITLE, letter, x + (size - ui.width(Font.TITLE, letter)) / 2, y + size / 2, Look.fade(0xFFFFFFFF, alpha * 0.9f));
	}

	/** The newest wishes first, that is what the player looks at. */
	private void load() {
		while (running < AT_ONCE && !wishes.isEmpty()) {
			Wish wish = wishes.pop();
			running++;
			desk.ask(() -> {
				byte[] file = wish.loader().load();
				return file == null ? null : round(Picture.read(file).square(wish.pixels()), wish.round());
			}, picture -> wish.slot().picture = picture, problem -> { }).whenComplete((done, problem) -> running--);
		}
	}

	/** Cuts the corners off. */
	private static Picture round(Picture square, float radius) {
		int size = square.width();
		int[] argb = square.argb().clone();
		for (int i = 0; i < argb.length; i++) {
			float x = Math.max(0, Math.max(radius - (i % size + 0.5f), i % size + 0.5f - (size - radius)));
			float y = Math.max(0, Math.max(radius - (i / size + 0.5f), i / size + 0.5f - (size - radius)));
			float inside = Math.max(0, Math.min(1, radius - (float) Math.hypot(x, y) + 0.5f));
			if (x > 0 && y > 0) argb[i] = Look.fade(argb[i], inside);
		}
		return new Picture(size, size, argb);
	}
}
