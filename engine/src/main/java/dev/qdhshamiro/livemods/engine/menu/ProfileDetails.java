package dev.qdhshamiro.livemods.engine.menu;

import java.util.List;

import dev.qdhshamiro.livemods.engine.menu.Ui.Style;
import dev.qdhshamiro.livemods.engine.profile.Profiles.Profile;

/** Servers of a profile, and how to change or delete it. */
final class ProfileDetails implements Dialog {
	private final Menu menu;
	private final Desk desk;
	private final String name;
	private final TextBox address = new TextBox();
	private boolean sure;

	ProfileDetails(Menu menu, String name) {
		this.menu = menu;
		desk = menu.desk();
		this.name = name;
		if (desk.game().server() != null) address.set(desk.game().server());
	}

	private Profile profile() {
		return desk.profiles().stream().filter(profile -> profile.name().equals(name)).findFirst().orElse(null);
	}

	@Override
	public float height(Ui ui, float width) {
		Profile profile = profile();
		int servers = profile == null ? 0 : profile.servers().size();
		return 30 + servers * Look.ROW + (servers == 0 ? 0 : 4) + Look.ROW + 14 + Look.ROW;
	}

	@Override
	public void draw(Ui ui, Area area) {
		Profile profile = profile();
		if (profile == null) {
			menu.close();
			return;
		}
		ui.text(Font.TITLE, name, area.x(), area.y() + 6, area.width(), Look.TEXT);
		ui.text(Font.SMALL, "Goes on by itself on these servers, and back when you leave.", area.x(), area.y() + 21, area.width(), Look.MUTED);
		float y = area.y() + 30;
		for (String server : List.copyOf(profile.servers())) {
			ui.icon(Icon.SERVER, area.x(), y + Look.ROW / 2, Look.MUTED);
			ui.text(Font.BODY, server, area.x() + 15, y + Look.ROW / 2, area.width() - 40, Look.TEXT);
			if (ui.iconButton("server:" + server, area.right() - Look.ROW, y, Icon.CLOSE, "Take this server off")) desk.setServer(profile, server, false);
			y += Look.ROW;
		}
		if (!profile.servers().isEmpty()) y += 4;
		float width = ui.buttonWidth(Icon.ADD, "Add");
		boolean add = ui.field("field:server", new Area(area.x(), y, area.width() - width - 4, Look.ROW), address, null, "Address, for example mc.example.net", false, true);
		add |= ui.button("server/add", area.right() - width, y, Icon.ADD, "Add", Style.NORMAL);
		if (add && !address.text().isBlank()) {
			desk.setServer(profile, address.text(), true);
			address.set("");
		}
		y = area.bottom() - Look.ROW;
		String delete = sure ? "Really delete" : "Delete";
		if (ui.button("profile/delete", area.x(), y, Icon.REMOVE, delete, Style.DANGER)) {
			if (sure) {
				desk.delete(profile);
				menu.close();
			}
			sure = true;
		}
		String save = "Save what is on now";
		if (ui.button("profile/again", area.right() - ui.buttonWidth(Icon.SAVE, save), y, Icon.SAVE, save, Style.NORMAL)) {
			desk.save(name);
			menu.close();
		}
	}
}
