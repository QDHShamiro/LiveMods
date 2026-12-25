package dev.qdhshamiro.livemods.engine.menu;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import dev.qdhshamiro.livemods.engine.menu.Input.Key;
import dev.qdhshamiro.livemods.engine.menu.Input.Press;
import dev.qdhshamiro.livemods.engine.menu.Input.Stroke;

/**
 * Buttons, switches and lists. They are drawn new in every frame and tell right away whether they were clicked, so nothing
 * has to be kept in step with the mods. Only what moves or has the focus is remembered, by its id.
 */
final class Ui {
	private static final float WHEEL = 34;
	private static final int MOST_TEXTS = 4000;

	enum Style {
		/** The one thing to do here. */
		MAIN, NORMAL, QUIET, DANGER
	}

	private record Cut(Font font, String text, int width, int lines) {
	}

	/** One list that scrolls, kept as long as the menu is open. */
	private static final class Scroll {
		private float target;
		private float now;
		private float grabbed = Float.NaN;
	}

	private final Supplier<String> clipboard;
	private final Map<String, Float> moving = new HashMap<>();
	private final Map<String, Scroll> scrolls = new HashMap<>();
	private final Map<Cut, List<String>> texts = new HashMap<>();
	private final Deque<Area> clips = new ArrayDeque<>();
	private final List<String> order = new ArrayList<>();
	private Canvas canvas;
	private Input input;
	private float mouseX;
	private float mouseY;
	private float seconds;
	private float time;
	private float wheel;
	private Press press;
	private Press kept;
	private List<Stroke> strokes = List.of();
	private String typed = "";
	private String focus = "";
	private boolean focusShows;
	private boolean deaf;
	private String tip = "";
	private Area tipOf;

	Ui(Supplier<String> clipboard) {
		this.clipboard = clipboard;
	}

	void begin(Canvas canvas, Input input, float mouseX, float mouseY, float seconds) {
		this.canvas = canvas;
		this.input = input;
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		this.seconds = Math.min(seconds, 0.1f);
		time += this.seconds;
		press = input.takePress();
		strokes = input.takeStrokes();
		typed = input.takeTyped();
		wheel = input.takeScroll();
		if (press != null) {
			focus = "";
			focusShows = false;
		}
		order.clear();
		tip = "";
		deaf = false;
		if (texts.size() > MOST_TEXTS) texts.clear();
	}

	/** Draws what is above everything else and moves the focus. */
	void end() {
		for (Stroke stroke : strokes) {
			if (stroke.key() != Key.TAB || order.isEmpty()) continue;
			int place = order.indexOf(focus);
			int next = stroke.shift() ? (place <= 0 ? order.size() : place) - 1 : (place + 1) % order.size();
			focus = order.get(next);
			focusShows = true;
		}
		if (!tip.isEmpty()) drawTip();
	}

	private void drawTip() {
		List<String> lines = wrap(Font.SMALL, tip, 180, 5);
		float width = 0;
		for (String line : lines) width = Math.max(width, canvas.textWidth(Font.SMALL, line));
		float height = lines.size() * 9 + 7;
		float x = Math.max(4, Math.min(tipOf.x() + tipOf.width() / 2 - width / 2 - 6, canvas.width() - width - 16));
		float y = tipOf.bottom() + 4;
		if (y + height > canvas.height() - 4) y = tipOf.y() - height - 4;
		canvas.box(x - 0.5f, y - 0.5f, width + 13, height + 1, 4, Look.LINE);
		canvas.box(x, y, width + 12, height, 3.5f, Look.RAIL);
		for (int i = 0; i < lines.size(); i++) canvas.text(Font.SMALL, lines.get(i), x + 6, y + 10 + i * 9, Look.TEXT);
	}

	Canvas canvas() {
		return canvas;
	}

	float time() {
		return time;
	}

	/** While this is on nothing reacts, because something else is in front of it. */
	void deaf(boolean on) {
		deaf = on;
	}

	boolean hovers(Area area) {
		return !deaf && area.contains(mouseX, mouseY) && (clips.isEmpty() || clips.peek().contains(mouseX, mouseY));
	}

	private boolean pressed(Area area, int button) {
		return !deaf && press != null && press.button() == button && area.contains(press.x(), press.y()) && (clips.isEmpty() || clips.peek().contains(press.x(), press.y()));
	}

	/** Whether a click has hit nothing in there. */
	boolean pressedOutside(Area area) {
		return !deaf && press != null && !area.contains(press.x(), press.y());
	}

	/** The click belongs to whoever took it first. */
	private boolean take(Area area, int button) {
		if (!pressed(area, button)) return false;
		press = null;
		return true;
	}

	/** Keeps a click for something that is drawn later but lies in front. */
	void keep(Area front) {
		if (press == null || !front.contains(press.x(), press.y())) return;
		kept = press;
		press = null;
	}

	/** Now the click that was kept counts. */
	void giveBack() {
		if (kept != null) press = kept;
		kept = null;
	}

	boolean takeRight(Area area) {
		return take(area, 1);
	}

	/** @return whether this key was pressed */
	boolean takeKey(Key key) {
		return !deaf && strokes.stream().anyMatch(stroke -> stroke.key() == key);
	}

	boolean isTyping() {
		return focus.startsWith("field:");
	}

	/** Something that can be clicked, or chosen with Tab and Enter. */
	boolean press(String id, Area area) {
		if (deaf) return false;
		order.add(id);
		if (take(area, 0)) return true;
		return hasFocus(id) && takeKey(Key.ENTER);
	}

	boolean hasFocus(String id) {
		return !deaf && focusShows && focus.equals(id);
	}

	String focus() {
		return focus;
	}

	void focus(String id) {
		focus = id;
	}

	void tip(Area area, String text) {
		if (!hovers(area)) return;
		tip = text;
		tipOf = area;
	}

	/** @return a value on its way to the target. It starts there, so nothing moves when the menu opens */
	float move(String id, float target) {
		float before = moving.getOrDefault(id, target);
		float now = before + (target - before) * (1 - (float) Math.exp(-18 * seconds));
		if (Math.abs(now - target) < 0.004f) now = target;
		moving.put(id, now);
		return now;
	}

	float move(String id, boolean target) {
		return move(id, target ? 1 : 0);
	}

	/** Lets {@link #move} start here. */
	void start(String id, float value) {
		moving.put(id, value);
	}

	void box(Area area, float radius, int color) {
		if (area.width() > 0 && area.height() > 0) canvas.box(area.x(), area.y(), area.width(), area.height(), radius, color);
	}

	/** A box with a thin line around it, which stands for the focus if it is there. */
	void frame(String id, Area area, float radius, int line, int color) {
		box(area, radius, hasFocus(id) ? Look.BLUE : line);
		box(area.inset(hasFocus(id) ? 1 : 0.5f), radius - 0.5f, color);
	}

	float width(Font font, String text) {
		return canvas.textWidth(font, text);
	}

	/** @param middle of the line */
	void text(Font font, String text, float x, float middle, int color) {
		canvas.text(font, text, x, middle + font.drop(), color);
	}

	/** Ends with three dots if it is too long. @return where it ends */
	float text(Font font, String text, float x, float middle, float width, int color) {
		String fitting = wrap(font, text, width, 1).get(0);
		text(font, fitting, x, middle, color);
		return x + width(font, fitting);
	}

	void icon(Icon icon, float x, float middle, int color) {
		text(Font.ICON, icon.text, x, middle, color);
	}

	/** @return the lines, at least one. The last one ends with three dots if there was more */
	List<String> wrap(Font font, String text, float width, int most) {
		return texts.computeIfAbsent(new Cut(font, text, (int) width, most), cut -> split(font, text.strip(), width, most));
	}

	private List<String> split(Font font, String text, float width, int most) {
		List<String> lines = new ArrayList<>();
		String rest = text.replaceAll("\\s+", " ");
		while (lines.size() < most - 1 && width(font, rest) > width) {
			int fits = fitting(font, rest, width);
			int space = rest.lastIndexOf(' ', fits);
			int end = space > 0 ? space : Math.max(1, fits);
			lines.add(rest.substring(0, end));
			rest = rest.substring(end).strip();
		}
		if (width(font, rest) > width) rest = rest.substring(0, fitting(font, rest, width - width(font, "…"))).strip() + "…";
		lines.add(rest);
		return List.copyOf(lines);
	}

	private int fitting(Font font, String text, float width) {
		int low = 0;
		int high = text.length();
		while (low < high) {
			int middle = (low + high + 1) / 2;
			if (width(font, text.substring(0, middle)) <= width) low = middle;
			else high = middle - 1;
		}
		return low > 0 && Character.isHighSurrogate(text.charAt(low - 1)) ? low - 1 : low;
	}

	float buttonWidth(Icon icon, String label) {
		return (icon == null ? 0 : label.isEmpty() ? 9 : 13) + (label.isEmpty() ? 0 : width(Font.BODY, label)) + (label.isEmpty() ? 9 : 16);
	}

	boolean button(String id, Area area, Icon icon, String label, Style style) {
		boolean clicked = press(id, area);
		float hover = move(id, hovers(area));
		int back = switch (style) {
			case MAIN -> Look.mix(Look.GREEN, 0xFF63E398, hover);
			case NORMAL -> Look.mix(0xFF2A2E36, 0xFF363B45, hover);
			case QUIET -> Look.fade(0xFF2A2E36, hover);
			case DANGER -> Look.mix(0xFF3A2226, 0xFF542B30, hover);
		};
		int front = switch (style) {
			case MAIN -> Look.GREEN_DARK;
			case NORMAL -> Look.TEXT;
			case QUIET -> Look.mix(Look.MUTED, Look.TEXT, hover);
			case DANGER -> 0xFFFF9B9B;
		};
		if (hasFocus(id)) box(area.inset(-1), Look.RADIUS + 1, Look.BLUE);
		box(area, Look.RADIUS, back);
		float content = buttonWidth(icon, label) - (label.isEmpty() ? 9 : 16);
		float x = area.x() + Math.max(4, (area.width() - content) / 2);
		if (icon != null) icon(icon, x, area.middle(), front);
		if (!label.isEmpty()) text(Font.BODY, label, x + (icon == null ? 0 : 13), area.middle(), area.right() - x - (icon == null ? 4 : 17), front);
		return clicked;
	}

	/** As wide as its label. */
	boolean button(String id, float x, float y, Icon icon, String label, Style style) {
		return button(id, new Area(x, y, buttonWidth(icon, label), Look.ROW), icon, label, style);
	}

	boolean iconButton(String id, float x, float y, Icon icon, String tip) {
		Area area = new Area(x, y, Look.ROW, Look.ROW);
		tip(area, tip);
		return button(id, area, icon, "", Style.QUIET);
	}

	/** One choice of several. */
	boolean chip(String id, Area area, String label, boolean chosen) {
		boolean clicked = press(id, area);
		float hover = move(id, hovers(area));
		float on = move(id + "/on", chosen);
		if (hasFocus(id)) box(area.inset(-1), Look.RADIUS + 1, Look.BLUE);
		box(area, Look.RADIUS, Look.mix(Look.fade(0xFF2A2E36, hover * 0.7f), 0xFF343943, on));
		text(Font.BODY, label, area.x() + (area.width() - width(Font.BODY, label)) / 2, area.middle(), Look.mix(Look.MUTED, Look.TEXT, Math.max(on, hover)));
		return clicked;
	}

	/** Choices next to each other, one of them is chosen. @return where they start */
	float chips(String id, float right, float y, List<String> labels, int chosen, IntConsumer choose) {
		float x = right + 2;
		for (String label : labels) x -= chipWidth(label) + 2;
		float left = x;
		for (int i = 0; i < labels.size(); i++) {
			Area area = new Area(x, y, chipWidth(labels.get(i)), Look.ROW);
			if (chip(id + ":" + i, area, labels.get(i), i == chosen)) choose.accept(i);
			x = area.right() + 2;
		}
		return left;
	}

	float chipsWidth(List<String> labels) {
		float width = -2;
		for (String label : labels) width += chipWidth(label) + 2;
		return width;
	}

	float chipWidth(String label) {
		return width(Font.BODY, label) + 14;
	}

	static final float SWITCH_WIDTH = 22;
	static final float SWITCH_HEIGHT = 12;

	/** Only the picture of a switch, whoever draws it handles the click. */
	void drawSwitch(String id, float x, float middle, boolean on, float hover) {
		float at = move(id + "/switch", on);
		float y = middle - SWITCH_HEIGHT / 2;
		canvas.box(x, y, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT / 2, Look.mix(Look.mix(Look.TRACK, 0xFF4A505C, hover), Look.mix(Look.GREEN, 0xFF63E398, hover), at));
		canvas.box(x + 2 + at * (SWITCH_WIDTH - SWITCH_HEIGHT), y + 2, SWITCH_HEIGHT - 4, SWITCH_HEIGHT - 4, SWITCH_HEIGHT / 2 - 2, Look.KNOB);
	}

	boolean flip(String id, float x, float middle, boolean on) {
		Area area = new Area(x, middle - SWITCH_HEIGHT / 2, SWITCH_WIDTH, SWITCH_HEIGHT);
		boolean clicked = press(id, area.inset(-3));
		if (hasFocus(id)) box(area.inset(-1.5f), SWITCH_HEIGHT / 2 + 1.5f, Look.BLUE);
		drawSwitch(id, x, middle, on, move(id, hovers(area.inset(-3))));
		return clicked;
	}

	/**
	 * @param greedy gets what the player types if nothing else has the focus
	 * @return whether Enter was pressed in there
	 */
	boolean field(String id, Area area, TextBox box, Icon icon, String hint, boolean secret, boolean greedy) {
		if (!deaf) order.add(id);
		if (take(area, 0)) focus = id;
		boolean wanted = !typed.isEmpty() || takeKey(Key.PASTE);
		if (greedy && !deaf && (takeKey(Key.FIND) || wanted && !focus.startsWith("field:"))) focus = id;
		boolean typing = !deaf && focus.equals(id);
		boolean entered = false;
		if (typing) {
			if (!typed.isEmpty()) box.insert(typed);
			for (Stroke stroke : strokes) {
				if (stroke.key() == Key.PASTE) box.insert(clipboard.get());
				else if (stroke.key() == Key.ENTER) entered = true;
				else box.press(stroke.key(), stroke.control());
			}
		}
		box(area, Look.RADIUS, typing ? Look.GREEN : Look.LINE);
		box(area.inset(0.5f), Look.RADIUS - 0.5f, Look.FIELD);
		float x = area.x() + 6;
		if (icon != null) {
			icon(icon, x, area.middle(), Look.MUTED);
			x += 14;
		}
		String text = secret ? "•".repeat(box.text().length()) : box.text();
		Area inner = new Area(x, area.y(), area.right() - x - 6, area.height());
		if (text.isEmpty()) text(Font.BODY, hint, x, area.middle(), inner.width(), Look.FAINT);
		float caret = width(Font.BODY, text.substring(0, box.caret()));
		float shift = Math.max(0, caret - inner.width() + 2);
		clip(inner);
		text(Font.BODY, text, x - shift, area.middle(), Look.TEXT);
		if (typing && time % 1 < 0.6f) canvas.box(x - shift + caret, area.middle() - 5, 1, 10, 0, Look.TEXT);
		unclip();
		return entered;
	}

	void clip(Area area) {
		Area inner = clips.isEmpty() ? area : clips.peek().common(area);
		clips.push(inner);
		canvas.clip(area.x(), area.y(), area.width(), area.height());
	}

	void unclip() {
		clips.pop();
		canvas.unclip();
	}

	/** Everything until {@link #unclip()} belongs to the list. @return where its content starts */
	float scroll(String id, Area area, float height) {
		Scroll scroll = scrolls.computeIfAbsent(id, key -> new Scroll());
		float most = Math.max(0, height - area.height());
		if (hovers(area)) scroll.target -= wheel * WHEEL;
		if (takeKey(Key.PAGE_DOWN)) scroll.target += area.height() - 20;
		if (takeKey(Key.PAGE_UP)) scroll.target -= area.height() - 20;
		if (most > 0) drag(scroll, area, height, most);
		scroll.target = Math.max(0, Math.min(most, scroll.target));
		scroll.now += (scroll.target - scroll.now) * (1 - (float) Math.exp(-20 * seconds));
		if (Math.abs(scroll.now - scroll.target) < 0.25f) scroll.now = scroll.target;
		scroll.now = Math.max(0, Math.min(most, scroll.now));
		clip(area);
		return area.y() - Math.round(scroll.now * canvas.scale()) / (float) canvas.scale();
	}

	/** The small bar next to the list. */
	private void drag(Scroll scroll, Area area, float height, float most) {
		float size = Math.max(16, area.height() * area.height() / height);
		Area track = new Area(area.right() + 2, area.y(), 5, area.height());
		float room = area.height() - size;
		float y = area.y() + scroll.now / most * room;
		if (pressed(track, 0)) {
			scroll.grabbed = press.y() >= y && press.y() < y + size ? press.y() - y : size / 2;
			press = null;
		}
		if (!input.isDown() || deaf) scroll.grabbed = Float.NaN;
		boolean dragging = !Float.isNaN(scroll.grabbed);
		if (dragging) {
			scroll.target = (mouseY - scroll.grabbed - area.y()) / room * most;
			scroll.now = Math.max(0, Math.min(most, scroll.target));
			y = area.y() + scroll.now / most * room;
		}
		canvas.box(track.x() + 1, y, 3, size, 1.5f, dragging || hovers(track) ? Look.FAINT : Look.LINE);
	}

	/** The list starts at its top again. */
	void top(String id) {
		scrolls.remove(id);
	}

	/** Whether the player will see this soon, for lists that get longer. */
	static boolean isNear(Area list, float y) {
		return y < list.bottom() + list.height();
	}

	static boolean isVisible(Area list, float y, float height) {
		return y + height > list.y() && y < list.bottom();
	}
}
