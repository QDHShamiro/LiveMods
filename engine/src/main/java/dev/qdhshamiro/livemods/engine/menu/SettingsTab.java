package dev.qdhshamiro.livemods.engine.menu;

import java.net.URI;
import java.util.List;

import dev.qdhshamiro.livemods.engine.menu.Ui.Style;

/** The few things to choose, and who made this. */
final class SettingsTab implements Tab {
	private static final URI KEYS = URI.create("https://console.curseforge.com/");
	private static final URI HOME = URI.create("https://github.com/QDHShamiro/LiveMods");

	private interface Side {
		void draw(float right, float middle);
	}

	private final Desk desk;
	private final TextBox key = new TextBox();
	private float height;
	private float y;

	SettingsTab(Menu menu) {
		desk = menu.desk();
	}

	@Override
	public String title() {
		return "Settings";
	}

	@Override
	public Icon icon() {
		return Icon.SETTINGS;
	}

	@Override
	public void draw(Ui ui, Area area) {
		float top = ui.scroll("settings", area, height);
		y = top;
		boolean boost = desk.settings().boost();
		row(ui, area, "Boost", "Lets LiveMods change parts of the game that are already in use, so more mods can join without a restart. Turning it off works after a restart.", 40, (right, middle) -> {
			if (ui.flip("boost", right - Ui.SWITCH_WIDTH, middle, boost)) desk.keep(() -> desk.settings().setBoost(!boost));
		});
		boolean watch = desk.settings().watch();
		row(ui, area, "Watch the mods folder", "Tells you when a new file is in there.", 40, (right, middle) -> {
			if (ui.flip("watch", right - Ui.SWITCH_WIDTH, middle, watch)) desk.keep(() -> desk.settings().setWatch(!watch));
		});
		curseForge(ui, area);
		String folder = "Open mods folder";
		row(ui, area, "Quick restart", "Closes the game and brings you back to the same server or world.", 90, (right, middle) -> {
			if (ui.button("restart", right - ui.buttonWidth(Icon.RESTART, "Restart"), middle - Look.ROW / 2, Icon.RESTART, "Restart", Style.NORMAL)) desk.game().restart();
		});
		row(ui, area, "Files", "Removed mods wait in livemods/removed, nothing is deleted.", 120, (right, middle) -> {
			if (ui.button("folder", right - ui.buttonWidth(Icon.FOLDER, folder), middle - Look.ROW / 2, Icon.FOLDER, folder, Style.NORMAL)) desk.game().open(desk.game().folder().resolve("mods"));
		});
		row(ui, area, "LiveMods by QDHShamiro", "Free and open source, LGPL-3.0.", 90, (right, middle) -> {
			if (ui.button("home", right - ui.buttonWidth(Icon.LINK, "GitHub"), middle - Look.ROW / 2, Icon.LINK, "GitHub", Style.NORMAL)) desk.browse(HOME);
		});
		height = y - top;
		ui.unclip();
	}

	private void curseForge(Ui ui, Area area) {
		boolean has = !desk.settings().curseForgeKey().isEmpty();
		row(ui, area, "CurseForge", has ? "Your key is saved on this computer only." : "Searching there needs a free key of your own. It stays on this computer.", 90, (right, middle) -> {
			if (has && ui.button("key/remove", right - ui.buttonWidth(null, "Remove key"), middle - Look.ROW / 2, null, "Remove key", Style.NORMAL)) desk.keep(() -> desk.settings().setCurseForgeKey(""));
			if (!has && ui.button("key/get", right - ui.buttonWidth(Icon.LINK, "Get a key"), middle - Look.ROW / 2, Icon.LINK, "Get a key", Style.NORMAL)) desk.browse(KEYS);
		});
		if (has) return;
		y -= 6;
		float width = ui.buttonWidth(null, "Save");
		boolean save = ui.field("field:key", new Area(area.x(), y, Math.min(260, area.width() - width - 4), Look.ROW), key, null, "Paste the key here", true, false);
		save |= ui.button("key/save", area.x() + Math.min(260, area.width() - width - 4) + 4, y, null, "Save", Style.NORMAL);
		if (save && !key.text().isBlank()) {
			desk.keep(() -> desk.settings().setCurseForgeKey(key.text()));
			key.set("");
		}
		y += Look.ROW + 14;
	}

	/** @param side how much room the button on the right gets */
	private void row(Ui ui, Area area, String title, String text, float side, Side button) {
		List<String> lines = ui.wrap(Font.SMALL, text, Math.min(320, area.width() - side - 12), 4);
		ui.text(Font.BOLD, title, area.x(), y + 7, area.width() - side - 12, Look.TEXT);
		for (int i = 0; i < lines.size(); i++) ui.text(Font.SMALL, lines.get(i), area.x(), y + 19 + i * 9.5f, Look.MUTED);
		float height = 16 + lines.size() * 9.5f;
		button.draw(area.right() - 1, y + height / 2);
		y += height + 14;
	}
}
