package dev.qdhshamiro.livemods.engine.menu;

import java.util.List;

import dev.qdhshamiro.livemods.engine.menu.Ui.Style;
import dev.qdhshamiro.livemods.engine.profile.Profiles.Profile;

/** Sets of mods, each of them one click away or bound to a server. */
final class ProfilesTab implements Tab {
	private static final float ROW = 36;

	private final Menu menu;
	private final Desk desk;
	private final TextBox name = new TextBox();

	ProfilesTab(Menu menu) {
		this.menu = menu;
		desk = menu.desk();
	}

	@Override
	public String title() {
		return "Profiles";
	}

	@Override
	public Icon icon() {
		return Icon.PROFILES;
	}

	@Override
	public void draw(Ui ui, Area area) {
		String label = "Save what is on now";
		float width = ui.buttonWidth(Icon.SAVE, label);
		String other = "From a launcher";
		boolean isWide = area.width() - width - ui.buttonWidth(Icon.FOLDER, other) - 8 >= Menu.FIELD;
		float right = area.right() - (isWide ? ui.buttonWidth(Icon.FOLDER, other) : Look.ROW);
		if (isWide ? ui.button("profile/load", right, area.y(), Icon.FOLDER, other, Style.NORMAL) : ui.iconButton("profile/load", right, area.y(), Icon.FOLDER, other)) menu.show(new LauncherDialog(menu));
		right -= 4;
		boolean save = ui.field("field:profile", new Area(area.x(), area.y(), right - area.x() - width - 4, Look.ROW), name, null, "Name, for example PvP", false, true);
		save |= ui.button("profile/save", right - width, area.y(), Icon.SAVE, label, name.text().isBlank() ? Style.NORMAL : Style.MAIN);
		if (save && name.text().isBlank()) ui.focus("field:profile");
		else if (save) {
			desk.save(name.text().strip());
			name.set("");
		}
		Area list = area.withoutTop(Look.ROW + Look.GAP + 2);
		List<Profile> profiles = desk.profiles();
		if (profiles.isEmpty()) {
			List<String> lines = ui.wrap(Font.BODY, "Turn your mods on and off the way you want them, then save that here. Or load a profile of another launcher, its mods join while you play. A profile can also go on by itself when you join a server.", Math.min(330, list.width()), 7);
			for (int i = 0; i < lines.size(); i++) ui.text(Font.BODY, lines.get(i), list.x(), list.y() + 10 + i * 11, Look.MUTED);
			return;
		}
		float top = ui.scroll("profiles", list, profiles.size() * (ROW + 4) - 4);
		for (int i = 0; i < profiles.size(); i++) {
			Area row = new Area(list.x(), top + i * (ROW + 4), list.width(), ROW);
			if (Ui.isVisible(list, row.y(), ROW)) row(ui, row, profiles.get(i));
		}
		ui.unclip();
	}

	private void row(Ui ui, Area row, Profile profile) {
		String id = "profile:" + profile.name();
		boolean active = desk.isActive(profile);
		float hover = ui.move(id + "/hover", ui.hovers(row));
		ui.frame(id, row, Look.RADIUS + 1, Look.mix(Look.CARD, Look.LINE, hover), Look.mix(Look.CARD, Look.CARD_HOVER, hover));
		float y = row.y() + (ROW - Look.ROW) / 2;
		float x = row.right() - 8 - Look.ROW;
		if (ui.iconButton(id + "/more", x, y, Icon.MORE, "Servers, save again, delete")) menu.show(new ProfileDetails(menu, profile.name()));
		boolean busy = desk.isBusy(id);
		String label = active ? "On" : "Turn on";
		x -= ui.buttonWidth(active ? Icon.CHECK : null, label) + 4;
		if (busy) {
			menu.dots(ui, x + 12, row.middle());
		} else if (active) {
			ui.icon(Icon.CHECK, x + 8, row.middle(), Look.GREEN);
			ui.text(Font.BODY, label, x + 21, row.middle(), Look.MUTED);
		} else if (ui.button(id, x, y, null, label, Style.MAIN)) {
			desk.apply(profile);
		}
		float room = x - row.x() - 18;
		ui.text(Font.BOLD, profile.name(), row.x() + 9, row.y() + 12, room, Look.TEXT);
		int missing = desk.missing(profile).size();
		String servers = profile.servers().isEmpty() ? "" : ", by itself on " + String.join(", ", profile.servers());
		ui.text(Font.SMALL, profile.on().size() + " on, " + profile.off().size() + " off" + (missing == 0 ? "" : ", " + missing + " to get") + servers, row.x() + 9, row.y() + 25, room, Look.MUTED);
	}
}
