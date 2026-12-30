package dev.qdhshamiro.livemods.engine.menu;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.engine.library.Library.Item;
import dev.qdhshamiro.livemods.engine.menu.Desk.Toast;
import dev.qdhshamiro.livemods.engine.menu.Input.Key;
import dev.qdhshamiro.livemods.engine.menu.Ui.Style;
import dev.qdhshamiro.livemods.engine.source.Kind;
import dev.qdhshamiro.livemods.engine.source.ModrinthPack;
import dev.qdhshamiro.livemods.engine.source.Project;

/** The window of LiveMods. The game gives it a place to draw and what the player does, once for every frame. */
public final class Menu {
	/** For {@link Font#BIG_ICON}. */
	public static final String LOGO = Icon.MODS.text;
	private static final float WIDEST = 660;
	private static final float HIGHEST = 410;
	private static final float MARGIN = 10;
	/** In a window that is hardly there nothing can be drawn. */
	private static final float SMALLEST = 100;
	/** Less is not enough for a search, then it gets a row for itself. */
	static final float FIELD = 90;
	/** Below this the names of the pages do not fit. */
	private static final float WIDE = 460;

	private final Desk desk;
	private final Icons icons;
	private final Ui ui;
	private final Input input = new Input();
	private final BrowseTab browse;
	private final SettingsTab settings;
	private final List<Tab> tabs;
	private Tab tab;
	private Dialog dialog;
	private List<Area> toastAreas = List.of();
	private long before;
	private boolean closing;

	public Menu(Desk desk) {
		this.desk = desk;
		icons = new Icons(desk);
		ui = new Ui(desk.game()::clipboard);
		browse = new BrowseTab(this);
		settings = new SettingsTab(this);
		tabs = List.of(new ModsTab(this), browse, new PacksTab(this), new ProfilesTab(this), settings);
		tab = tabs.get(0);
	}

	public Input input() {
		return input;
	}

	Desk desk() {
		return desk;
	}

	public void opened() {
		closing = false;
		before = 0;
		dialog = null;
		ui.start("open", 0);
		desk.open(true);
		tab.opened();
	}

	public void closed() {
		desk.open(false);
	}

	/** Files the player has dropped onto the window. They only come in after a question. */
	public void drop(List<Path> files) {
		List<Path> known = files.stream().filter(Menu::isKnown).toList();
		if (known.isEmpty()) desk.say("Drop mods, packs or a mods folder here", Desk.Tone.WARNING);
		else show(new DropDialog(this, known));
	}

	/** Whether this could be a mod, a pack, or a folder with mods. */
	public static boolean isKnown(Path file) {
		String name = file.toString();
		return name.endsWith(".jar") || name.endsWith(".jar" + Changes.STORED) || name.endsWith(".zip") || name.endsWith(ModrinthPack.ENDING) || Files.isDirectory(file);
	}

	/** Whether letters end up in a field right now, so they are no shortcuts. */
	public boolean isTyping() {
		return ui.isTyping();
	}

	/**
	 * Draws everything and does what the player wants.
	 *
	 * @return false if the menu wants to close
	 */
	public boolean frame(Canvas canvas, float mouseX, float mouseY) {
		if (canvas.width() < SMALLEST || canvas.height() < SMALLEST) return true;
		long now = System.nanoTime();
		ui.begin(canvas, input, mouseX, mouseY, before == 0 ? 0 : (now - before) / 1e9f);
		before = now;
		canvas.box(0, 0, canvas.width(), canvas.height(), 0, Look.fade(Look.SHADE, ui.move("open", 1)));

		float width = Math.min(WIDEST, canvas.width() - 2 * MARGIN);
		float height = Math.min(HIGHEST, canvas.height() - 2 * MARGIN);
		Area panel = new Area((canvas.width() - width) / 2, (canvas.height() - height) / 2 + (1 - ui.move("open", 1)) * 8, width, height);
		Dialog front = dialog;
		toastAreas.forEach(ui::keep);
		ui.deaf(front != null);
		ui.box(panel.inset(-0.5f), 9.5f, Look.LINE);
		ui.box(panel, 9, Look.PANEL);
		float rail = width < WIDE ? 30 : 118;
		rail(new Area(panel.x(), panel.y(), rail, height), rail > 30);
		tab.draw(ui, panel.withoutLeft(rail).inset(12));
		if (front != null) front(front, panel);
		else if (ui.takeKey(Key.ESCAPE)) closing = true;
		else if (ui.takeKey(Key.UNDO) && !ui.isTyping()) desk.undo();
		ui.deaf(false);
		ui.giveBack();
		toasts(panel);
		ui.end();
		return !closing;
	}

	private void front(Dialog front, Area panel) {
		float in = ui.move("dialog", 1);
		canvas().box(panel.x(), panel.y(), panel.width(), panel.height(), 9, Look.fade(0x99000000, in));
		ui.deaf(false);
		float width = Math.min(340, panel.width() - 24) - 28;
		float height = Math.min(front.height(ui, width), panel.height() - 24 - 28);
		Area inner = new Area(panel.x() + (panel.width() - width) / 2, panel.y() + (panel.height() - height) / 2 + (1 - in) * 6, width, height);
		Area box = inner.inset(-14);
		boolean outside = ui.pressedOutside(box) || ui.takeKey(Key.ESCAPE);
		ui.box(box.inset(-0.5f), 8.5f, Look.LINE);
		ui.box(box, 8, 0xFF191C21);
		front.draw(ui, inner);
		if (outside && dialog == front) dialog = null;
	}

	private Canvas canvas() {
		return ui.canvas();
	}

	private void rail(Area rail, boolean wide) {
		ui.box(rail, 9, Look.RAIL);
		canvas().box(rail.right() - 9, rail.y(), 9, rail.height(), 0, Look.RAIL);
		canvas().box(rail.right() - 0.5f, rail.y(), 0.5f, rail.height(), 0, Look.LINE);
		float x = rail.x() + (wide ? 8 : 5);
		float width = rail.width() - (wide ? 16 : 10);
		if (wide) {
			ui.text(Font.TITLE, "Live", x + 6, rail.y() + 19, Look.GREEN);
			ui.text(Font.TITLE, "Mods", x + 6 + ui.width(Font.TITLE, "Live"), rail.y() + 19, Look.TEXT);
		}
		float y = rail.y() + (wide ? 34 : 8);
		for (Tab one : tabs) {
			Area row = new Area(x, y, width, 20);
			if (ui.press("tab:" + one.title(), row)) go(one);
			if (!wide) ui.tip(row, one.title());
			float hover = ui.move("tab:" + one.title() + "/hover", ui.hovers(row));
			float chosen = ui.move("tab:" + one.title() + "/on", one == tab);
			if (ui.hasFocus("tab:" + one.title())) ui.box(row.inset(-1), Look.RADIUS + 1, Look.BLUE);
			ui.box(row, Look.RADIUS, Look.mix(Look.fade(Look.CARD, hover), 0xFF262A31, chosen));
			int color = Look.mix(Look.MUTED, Look.TEXT, Math.max(hover * 0.6f, chosen));
			ui.icon(one.icon(), x + 5.5f, row.middle(), Look.mix(color, Look.GREEN, chosen));
			if (wide) ui.text(Font.BODY, one.title(), x + 21, row.middle(), color);
			y += 22;
		}
		bottom(rail, x, width, wide);
	}

	/** Undo and what waits for a restart. */
	private void bottom(Area rail, float x, float width, boolean wide) {
		float y = rail.bottom() - (wide ? 8 : 5) - Look.ROW;
		if (desk.needsRestart()) {
			if (wide) {
				if (ui.button("rail/restart", new Area(x, y, width, Look.ROW), Icon.RESTART, desk.game().restartLabel(), Style.MAIN)) desk.game().restart();
				List<String> lines = ui.wrap(Font.SMALL, "Some changes finish with a restart. It loads while you play and brings you back.", width - 4, 5);
				y -= lines.size() * 9.5f + 3;
				for (int i = 0; i < lines.size(); i++) ui.text(Font.SMALL, lines.get(i), x + 2, y + 4 + i * 9.5f, Look.AMBER);
				y -= Look.ROW + 5;
			} else {
				if (ui.iconButton("rail/restart", x + 1, y, Icon.RESTART, "Some changes finish with a restart. Click to restart now.")) desk.game().restart();
				canvas().box(x + 15, y + 2, 4, 4, 2, Look.AMBER);
				y -= Look.ROW + 2;
			}
		}
		String last = desk.last();
		if (!last.isEmpty()) {
			Area undo = new Area(x, y, width, Look.ROW);
			if (!wide || ui.width(Font.BODY, last) > width - 26) ui.tip(undo, "Undo: " + last);
			if (ui.button("rail/undo", undo, Icon.UNDO, wide ? "Undo" : "", wide ? Style.NORMAL : Style.QUIET)) desk.undo();
			if (wide) {
				y -= 10;
				ui.text(Font.SMALL, last, x + 2, y + 3, width - 4, Look.FAINT);
			}
			y -= Look.ROW;
		}
		String step = desk.step();
		if (step.isEmpty()) return;
		dots(ui, x + 3, y + 8);
		if (!wide) return;
		List<String> lines = ui.wrap(Font.SMALL, step, width - 4, 3);
		y -= lines.size() * 9.5f - 2;
		for (int i = 0; i < lines.size(); i++) ui.text(Font.SMALL, lines.get(i), x + 2, y + i * 9.5f, Look.MUTED);
	}

	private void toasts(Area panel) {
		float y = panel.bottom() - 10;
		List<Toast> toasts = desk.toasts();
		List<Area> areas = new ArrayList<>();
		for (int i = toasts.size() - 1; i >= 0; i--) {
			Toast toast = toasts.get(i);
			String id = "toast:" + toast.text();
			float action = toast.action() == null ? 0 : ui.buttonWidth(null, toast.action()) + 6;
			List<String> lines = ui.wrap(Font.BODY, toast.text(), 210, 4);
			float width = 0;
			for (String line : lines) width = Math.max(width, ui.width(Font.BODY, line));
			width += 24 + action;
			float height = Math.max(24, lines.size() * 11 + 11);
			ui.start(id, ui.move(id, 1));
			Area box = new Area(panel.right() - 10 - width, y - height, width, height);
			areas.add(box);
			ui.box(box.inset(-0.5f), 6.5f, 0xFF3A3F49);
			ui.box(box, 6, 0xFF24282F);
			canvas().box(box.x() + 7, box.y() + 7, 2.5f, height - 14, 1.25f, color(toast));
			for (int line = 0; line < lines.size(); line++) ui.text(Font.BODY, lines.get(line), box.x() + 15, box.middle() + (line - (lines.size() - 1) / 2f) * 11, Look.TEXT);
			if (toast.action() != null && ui.button(id + "/run", box.right() - action, box.middle() - 8, null, toast.action(), Style.NORMAL)) {
				desk.dismiss(toast);
				toast.run().run();
			} else if (ui.press(id, box)) {
				desk.dismiss(toast);
			}
			y -= height + 5;
		}
		toastAreas = areas;
	}

	private static int color(Toast toast) {
		return switch (toast.tone()) {
			case GOOD -> Look.GREEN;
			case PLAIN -> Look.MUTED;
			case WARNING -> Look.AMBER;
			case BAD -> Look.RED;
		};
	}

	/** Id of what the next key goes to. */
	String focus() {
		return ui.focus();
	}

	void show(Dialog next) {
		dialog = next;
		ui.start("dialog", 0);
	}

	void close() {
		dialog = null;
	}

	private void go(Tab next) {
		if (tab == next) return;
		tab = next;
		ui.focus("");
		next.opened();
	}

	void browse(String words) {
		browse.look(words, Kind.MOD);
		go(browse);
	}

	void browse(Kind kind) {
		browse.look("", kind);
		go(browse);
	}

	void settings() {
		go(settings);
	}

	void icon(Ui ui, Item item, float x, float y, float size, float alpha) {
		icons.draw(ui, "mod:" + item.key(), item.about().name(), x, y, size, alpha, () -> desk.library().icon(item).orElse(null));
	}

	void icon(Ui ui, Project project, float x, float y, float size) {
		icons.draw(ui, "web:" + project.icon(), project.name(), x, y, size, 1, () -> BrowseTab.picture(desk, project.icon()));
	}

	/** Three dots that move while something is going on. */
	void dots(Ui ui, float x, float middle) {
		for (int i = 0; i < 3; i++) {
			float wave = (float) Math.max(0, Math.sin(ui.time() * 6 - i * 0.7));
			canvas().box(x + i * 6, middle - 1.5f - wave * 2, 3, 3, 1.5f, Look.mix(Look.FAINT, Look.GREEN, wave));
		}
	}
}
