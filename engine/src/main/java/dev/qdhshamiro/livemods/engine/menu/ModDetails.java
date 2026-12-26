package dev.qdhshamiro.livemods.engine.menu;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.library.JarInfo;
import dev.qdhshamiro.livemods.engine.menu.Desk.Mod;
import dev.qdhshamiro.livemods.engine.menu.Desk.State;
import dev.qdhshamiro.livemods.engine.menu.Ui.Style;

/** Everything about one mod. */
final class ModDetails implements Dialog {
	private static final int MOST_LINES = 6;

	private record Line(Font font, String text, int color, float space) {
	}

	private final Menu menu;
	private final Desk desk;
	private final Map<String, URI> links = new LinkedHashMap<>();
	private Mod mod;

	ModDetails(Menu menu, Mod mod) {
		this.menu = menu;
		desk = menu.desk();
		this.mod = mod;
		link("Website", "homepage");
		link("Source", "sources");
		link("Issues", "issues");
	}

	private void link(String label, String kind) {
		String address = mod.item().about().links().get(kind);
		if (address == null || !address.startsWith("https://") && !address.startsWith("http://")) return;
		try {
			URI page = URI.create(address);
			if (!links.containsValue(page)) links.put(label, page);
		} catch (IllegalArgumentException e) {
			// somebody wrote something else in there, then there is no button
		}
	}

	private List<Line> lines(Ui ui, float width) {
		List<Line> lines = new ArrayList<>();
		add(ui, lines, width, mod.item().about().summary(), Look.TEXT, MOST_LINES);
		add(ui, lines, width, what(), ModsTab.color(mod.state()) == Look.FAINT ? Look.MUTED : ModsTab.color(mod.state()), 3);
		int waiting = mod.on() ? LateMods.skipped(mod.item().id()).size() : 0;
		if (waiting > 0) add(ui, lines, width, (waiting == 1 ? "One of its changes to the game waits" : waiting + " of its changes to the game wait") + " for a restart.", Look.MUTED, 3);
		List<String> with = desk.with(mod);
		if (!with.isEmpty()) add(ui, lines, width, "Also goes off: " + String.join(", ", with), Look.MUTED, 3);
		if (!mod.item().inside().isEmpty()) add(ui, lines, width, "Brings along: " + String.join(", ", mod.item().inside()), Look.FAINT, 3);
		return lines;
	}

	private static void add(Ui ui, List<Line> lines, float width, String text, int color, int most) {
		if (text.isBlank()) return;
		float space = lines.isEmpty() ? 0 : 7;
		for (String line : ui.wrap(Font.BODY, text, width, most)) {
			lines.add(new Line(Font.BODY, line, color, space));
			space = 0;
		}
	}

	/** What the short word on the card means. */
	private String what() {
		String parts = mod.open() == 1 ? "One of its changes to the game has" : mod.open() + " of its changes to the game have";
		return switch (mod.state()) {
			case LIVE -> "Turns off and on right away.";
			case RESTART -> parts + " no switch. Turned off, the rest stops right away and these stop after a restart.";
			case PARTLY -> (mod.open() == 0 ? "" : parts + " no switch and still " + (mod.open() == 1 ? "runs. " : "run. ")) + threads() + "A restart finishes it.";
			case OFF -> "Off. Turns on right away.";
			case STUCK -> "It takes something away from the game, which would crash without it. So it only turns " + (mod.on() ? "off" : "on") + " with a restart.";
			case GOING -> "Still runs. The next restart turns it off.";
			case COMING -> "The next restart turns it on.";
			case ALWAYS -> "Always on, the game does not work without it.";
			case UPDATING -> "The new version starts with the next restart.";
			case REMOVED -> (mod.on() ? "Runs until you restart." : "Off.") + " Its file leaves the mods folder when the game closes.";
			case NEW -> "In your mods folder, but not running yet. Turn it on to add it now.";
			case LATER -> (desk.risk(mod) == null ? "Cannot join a running game" : desk.risk(mod)) + ". It starts with the next restart.";
			case STORED -> "Its file is turned off. Turn it on to add it now.";
			case BROKEN -> mod.item().problem() + ".";
		};
	}

	private String threads() {
		List<String> names = mod.threads();
		if (names.isEmpty()) return "";
		return (names.size() == 1 ? "A thread of it goes on: " : names.size() + " of its threads go on: ") + String.join(", ", names) + ". ";
	}

	@Override
	public float height(Ui ui, float width) {
		desk.mods().stream().filter(one -> one.item().key().equals(mod.item().key())).findFirst().ifPresent(now -> mod = now);
		float height = 40 + 10;
		for (Line line : lines(ui, width)) height += 11 + line.space();
		return height + 14 + Look.ROW;
	}

	@Override
	public void draw(Ui ui, Area area) {
		JarInfo about = mod.item().about();
		menu.icon(ui, mod.item(), area.x(), area.y(), 40, 1);
		float x = area.x() + 50;
		float room = area.right() - x - (mod.hasSwitch() ? Ui.SWITCH_WIDTH + 10 : 0);
		ui.text(Font.TITLE, about.name(), x, area.y() + 9, room, Look.TEXT);
		ui.text(Font.SMALL, about.version().isEmpty() ? "" : "Version " + about.version(), x, area.y() + 23, room, Look.MUTED);
		if (!about.authors().isEmpty()) ui.text(Font.SMALL, "by " + String.join(", ", about.authors()), x, area.y() + 33, room, Look.FAINT);
		if (mod.hasSwitch() && ui.flip("details/switch", area.right() - Ui.SWITCH_WIDTH, area.y() + 9, mod.on())) desk.turn(mod);

		float y = area.y() + 50;
		for (Line line : lines(ui, area.width())) {
			y += line.space();
			ui.text(line.font(), line.text(), area.x(), y + 5.5f, line.color());
			y += 11;
		}

		y = area.bottom() - Look.ROW;
		x = area.x();
		for (Map.Entry<String, URI> link : links.entrySet()) {
			if (ui.button("details/" + link.getKey(), x, y, null, link.getKey(), Style.QUIET)) desk.browse(link.getValue());
			x += ui.buttonWidth(null, link.getKey()) + 2;
		}
		x = area.right();
		if (desk.risk(mod) != null) {
			x -= ui.buttonWidth(null, "Try live");
			if (ui.button("details/try", x, y, null, "Try live", Style.QUIET)) {
				desk.tryLive(mod.item().jar());
				menu.close();
			}
			x -= 4;
		}
		if (mod.update() != null) {
			String label = "Update to " + mod.update().version();
			float width = Math.min(ui.buttonWidth(Icon.DOWNLOAD, label), 130);
			x -= width;
			if (ui.button("details/update", new Area(x, y, width, Look.ROW), Icon.DOWNLOAD, label, Style.MAIN)) {
				desk.update(mod);
				menu.close();
			}
			x -= 4;
		}
		if (desk.canRemove(mod)) {
			x -= ui.buttonWidth(Icon.REMOVE, "Remove");
			if (ui.button("details/remove", x, y, Icon.REMOVE, "Remove", Style.DANGER)) {
				desk.remove(mod);
				menu.close();
			}
		}
	}

	State state() {
		return mod.state();
	}
}
