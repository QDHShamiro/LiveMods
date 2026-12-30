package dev.qdhshamiro.livemods.engine.menu;

import java.util.List;

import dev.qdhshamiro.livemods.engine.profile.Launchers;
import dev.qdhshamiro.livemods.engine.profile.Launchers.Found;

/** The profiles of other launchers on this computer. One click and its mods are in the game. */
final class LauncherDialog implements Dialog {
	private static final float ROW = 24;
	private static final int MOST = 8;
	private static final String HINT = "Its files stay where they are, the game gets copies. You can also drop a Modrinth pack (.mrpack) or a mods folder onto this window.";

	private final Menu menu;
	/** Null while it still looks. */
	private List<Found> found;

	LauncherDialog(Menu menu) {
		this.menu = menu;
		Desk desk = menu.desk();
		desk.ask(() -> Launchers.find(desk.game().folder()), all -> found = all, problem -> found = List.of());
	}

	@Override
	public float height(Ui ui, float width) {
		int rows = found == null ? 1 : Math.max(1, Math.min(found.size(), MOST));
		return 22 + rows * ROW + 8 + ui.wrap(Font.SMALL, HINT, width, 4).size() * 9.5f;
	}

	@Override
	public void draw(Ui ui, Area area) {
		ui.text(Font.TITLE, "Load a profile", area.x(), area.y() + 6, area.width(), Look.TEXT);
		List<String> hint = ui.wrap(Font.SMALL, HINT, area.width(), 4);
		float bottom = area.bottom() - hint.size() * 9.5f;
		for (int i = 0; i < hint.size(); i++) ui.text(Font.SMALL, hint.get(i), area.x(), bottom + 5 + i * 9.5f, Look.MUTED);
		Area list = new Area(area.x(), area.y() + 22, area.width(), bottom - 8 - area.y() - 22);
		if (found == null) {
			menu.dots(ui, list.x(), list.y() + ROW / 2);
			return;
		}
		if (found.isEmpty()) {
			ui.text(Font.BODY, "No other profile with mods found", list.x(), list.y() + ROW / 2, list.width(), Look.MUTED);
			return;
		}
		float top = ui.scroll("launchers", list, found.size() * ROW);
		for (int i = 0; i < found.size(); i++) {
			Area row = new Area(list.x(), top + i * ROW, list.width(), ROW - 3);
			if (Ui.isVisible(list, row.y(), ROW)) row(ui, row, found.get(i));
		}
		ui.unclip();
	}

	private void row(Ui ui, Area row, Found one) {
		String id = "launcher:" + one.mods();
		boolean chosen = ui.press(id, row);
		float hover = ui.move(id + "/hover", ui.hovers(row));
		ui.frame(id, row, Look.RADIUS, Look.mix(Look.CARD, Look.LINE, hover), Look.mix(Look.CARD, Look.CARD_HOVER, hover));
		ui.tip(row, one.mods().toString());
		String count = one.count() + (one.count() == 1 ? " mod" : " mods");
		float width = ui.width(Font.SMALL, count);
		ui.icon(Icon.FOLDER, row.x() + 6, row.middle(), Look.MUTED);
		ui.text(Font.BODY, one.name(), row.x() + 21, row.middle(), row.width() - width - 36, Look.TEXT);
		ui.text(Font.SMALL, count, row.right() - width - 7, row.middle(), Look.MUTED);
		if (chosen) {
			menu.close();
			menu.desk().load(one.mods(), one.name());
		}
	}
}
