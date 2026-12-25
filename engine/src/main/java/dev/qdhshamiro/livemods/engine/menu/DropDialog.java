package dev.qdhshamiro.livemods.engine.menu;

import java.nio.file.Path;
import java.util.List;

import dev.qdhshamiro.livemods.engine.menu.Ui.Style;

/** Asks before files from anywhere come into the game. */
final class DropDialog implements Dialog {
	private static final int MOST = 6;
	private static final float LINE = 11;
	private static final String WARNING = "A mod can do everything on this computer that you can. Only add files from people you trust.";

	private final Menu menu;
	private final List<Path> files;

	DropDialog(Menu menu, List<Path> files) {
		this.menu = menu;
		this.files = files;
	}

	private int lines() {
		return Math.min(files.size(), MOST) + (files.size() > MOST ? 1 : 0);
	}

	private static List<String> warning(Ui ui, float width) {
		return ui.wrap(Font.BODY, WARNING, width, 4);
	}

	@Override
	public float height(Ui ui, float width) {
		return 22 + lines() * LINE + 6 + warning(ui, width).size() * LINE + 12 + Look.ROW;
	}

	@Override
	public void draw(Ui ui, Area area) {
		ui.text(Font.TITLE, files.size() == 1 ? "Add this file?" : "Add these " + files.size() + " files?", area.x(), area.y() + 6, area.width(), Look.TEXT);
		float y = area.y() + 22 + LINE / 2;
		for (Path file : files.subList(0, Math.min(files.size(), MOST))) {
			ui.text(Font.BODY, file.getFileName().toString(), area.x(), y, area.width(), Look.TEXT);
			y += LINE;
		}
		if (files.size() > MOST) {
			ui.text(Font.BODY, "and " + (files.size() - MOST) + " more", area.x(), y, area.width(), Look.MUTED);
			y += LINE;
		}
		y += 6;
		for (String line : warning(ui, area.width())) {
			ui.text(Font.BODY, line, area.x(), y, Look.AMBER);
			y += LINE;
		}
		y = area.bottom() - Look.ROW;
		float x = area.right() - ui.buttonWidth(Icon.ADD, "Add");
		if (ui.button("drop/add", x, y, Icon.ADD, "Add", Style.MAIN)) {
			menu.close();
			menu.desk().drop(files);
		}
		if (ui.button("drop/cancel", x - 4 - ui.buttonWidth(null, "Cancel"), y, null, "Cancel", Style.QUIET)) menu.close();
	}
}
