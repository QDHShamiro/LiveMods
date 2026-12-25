package dev.qdhshamiro.livemods.engine.menu;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import dev.qdhshamiro.livemods.engine.menu.Desk.Mod;
import dev.qdhshamiro.livemods.engine.menu.Desk.State;
import dev.qdhshamiro.livemods.engine.menu.Ui.Style;

/** All mods the player has. One click turns them on and off. */
final class ModsTab implements Tab {
	private static final float CARD_WIDTH = 158;
	private static final float CARD_HEIGHT = 40;

	private enum Filter {
		ALL("All"), ON("On"), OFF("Off"), UPDATES("Updates");

		private final String label;

		Filter(String label) {
			this.label = label;
		}

		private boolean shows(Mod mod) {
			return switch (this) {
				case ALL -> true;
				case ON -> mod.on();
				case OFF -> !mod.on();
				case UPDATES -> mod.update() != null || mod.state() == State.UPDATING;
			};
		}
	}

	private final Menu menu;
	private final Desk desk;
	private final TextBox words = new TextBox();
	private Filter filter = Filter.ALL;

	ModsTab(Menu menu) {
		this.menu = menu;
		desk = menu.desk();
	}

	@Override
	public String title() {
		return "Mods";
	}

	@Override
	public Icon icon() {
		return Icon.MODS;
	}

	@Override
	public void draw(Ui ui, Area area) {
		List<String> labels = Stream.of(Filter.values()).map(one -> one == Filter.UPDATES && desk.updates() > 0 ? one.label + " " + desk.updates() : one.label).toList();
		Area field = area.withoutRight(ui.chipsWidth(labels) + Look.GAP);
		boolean narrow = field.width() < Menu.FIELD;
		if (narrow) field = area;
		String before = words.text();
		ui.field("field:mods", new Area(field.x(), field.y(), field.width(), Look.ROW), words, Icon.SEARCH, "Search your mods", false, true);
		if (narrow) area = area.withoutTop(Look.ROW + Look.GAP);
		ui.chips("filter", narrow ? area.x() + ui.chipsWidth(labels) : area.right(), area.y(), labels, filter.ordinal(), chosen -> {
			filter = Filter.values()[chosen];
			ui.top("mods");
		});
		if (!before.equals(words.text())) ui.top("mods");

		Area list = area.withoutTop(Look.ROW + Look.GAP + 2);
		if (filter == Filter.UPDATES) list = updates(ui, list);
		List<Mod> shown = shown();
		if (shown.isEmpty()) empty(ui, list);
		else cards(ui, list, shown);
	}

	private Area updates(Ui ui, Area area) {
		long count = desk.updates();
		String text = desk.isChecking() ? "Looking for updates" : count == 0 ? "Everything Modrinth knows is up to date" : "New versions start with the next restart";
		ui.text(Font.BODY, text, area.x(), area.y() + Look.ROW / 2, area.width() - 80, Look.MUTED);
		if (count > 0 && ui.button("updateAll", area.right() - ui.buttonWidth(Icon.DOWNLOAD, "Update all"), area.y(), Icon.DOWNLOAD, "Update all", Style.MAIN)) desk.updateAll();
		if (count == 0 && !desk.isChecking() && ui.button("check", area.right() - ui.buttonWidth(Icon.UPDATE, "Check"), area.y(), Icon.UPDATE, "Check", Style.NORMAL)) desk.checkNow();
		return area.withoutTop(Look.ROW + Look.GAP);
	}

	private List<Mod> shown() {
		String wanted = words.text().strip().toLowerCase(Locale.ROOT);
		return desk.mods().stream().filter(filter::shows).filter(mod -> Stream.of(mod.name(), mod.item().id()).anyMatch(text -> text.toLowerCase(Locale.ROOT).contains(wanted)))
				.sorted(Comparator.comparing(ModsTab::rank).thenComparing(mod -> mod.name().toLowerCase(Locale.ROOT))).toList();
	}

	/** Nothing moves when a mod goes on or off. */
	private static int rank(Mod mod) {
		return switch (mod.state()) {
			case NEW, LATER, BROKEN -> 0;
			case LIVE, RESTART, STUCK, GOING, COMING, OFF, PARTLY, UPDATING -> 1;
			case STORED -> 2;
			case ALWAYS -> 3;
			case REMOVED -> 4;
		};
	}

	private void empty(Ui ui, Area area) {
		String wanted = words.text().strip();
		if (wanted.isEmpty()) {
			ui.text(Font.BODY, filter == Filter.OFF ? "No mod is off" : filter == Filter.UPDATES ? "" : "Nothing here", area.x(), area.y() + 14, Look.MUTED);
			return;
		}
		ui.text(Font.BODY, "None of your mods is called “" + wanted + "”", area.x(), area.y() + 14, area.width(), Look.MUTED);
		if (ui.button("elsewhere", area.x(), area.y() + 28, Icon.BROWSE, "Search on Modrinth", Style.NORMAL)) menu.browse(wanted);
	}

	private void cards(Ui ui, Area area, List<Mod> shown) {
		int columns = Math.max(1, (int) ((area.width() + Look.GAP) / (CARD_WIDTH + Look.GAP)));
		float width = (area.width() - (columns - 1) * Look.GAP) / columns;
		int rows = (shown.size() + columns - 1) / columns;
		float top = ui.scroll("mods", area, rows * (CARD_HEIGHT + Look.GAP) - Look.GAP);
		for (int i = 0; i < shown.size(); i++) {
			Area card = new Area(area.x() + i % columns * (width + Look.GAP), top + i / columns * (CARD_HEIGHT + Look.GAP), width, CARD_HEIGHT);
			if (Ui.isVisible(area, card.y(), card.height())) card(ui, card, shown.get(i));
		}
		ui.unclip();
	}

	private void card(Ui ui, Area card, Mod mod) {
		String id = "mod:" + mod.item().key();
		boolean hovers = ui.hovers(card);
		boolean busy = desk.isBusy(mod.item().jar() == null ? id : mod.item().jar().toString()) || desk.isBusy(mod.item().id());
		Area more = new Area(card.right() - 17, card.y() + 3, 14, 13);
		boolean details = ui.press(id + "/more", more) || ui.takeRight(card);
		boolean clicked = ui.press(id, card);
		if (details || clicked && !mod.hasSwitch()) menu.show(new ModDetails(menu, mod));
		else if (clicked && !busy) desk.turn(mod);

		float hover = ui.move(id + "/hover", hovers);
		float on = ui.move(id + "/bright", mod.on() ? 1 : 0.5f);
		ui.frame(id, card, Look.RADIUS + 1, Look.mix(Look.CARD, Look.LINE, hover), Look.mix(Look.CARD, Look.CARD_HOVER, hover));
		menu.icon(ui, mod.item(), card.x() + 7, card.y() + 7, 26, on);
		float x = card.x() + 40;
		float room = card.right() - x - 34;
		ui.text(Font.BOLD, mod.name(), x, card.y() + 14, hover > 0.02f || mod.hasSwitch() ? room : room + 26, Look.mix(Look.MUTED, Look.TEXT, on * 2 - 1));
		status(ui, mod, busy, x, card.y() + 27, room);
		if (hover > 0.02f || ui.hasFocus(id + "/more")) ui.icon(Icon.MORE, more.x() + 2.5f, more.middle(), ui.hovers(more) ? Look.TEXT : Look.fade(Look.MUTED, Math.max(hover, 0.5f)));
		if (busy) menu.dots(ui, card.right() - 26, card.y() + 27);
		else if (mod.hasSwitch()) ui.drawSwitch(id, card.right() - 7 - Ui.SWITCH_WIDTH, card.y() + 27, mod.on(), hover);
	}

	static int color(State state) {
		return switch (state) {
			case LIVE -> Look.GREEN;
			case RESTART, STUCK, GOING, COMING, PARTLY, LATER, UPDATING -> Look.AMBER;
			case NEW -> Look.BLUE;
			case BROKEN -> Look.RED;
			case OFF, ALWAYS, STORED, REMOVED -> Look.FAINT;
		};
	}

	private static void status(Ui ui, Mod mod, boolean busy, float x, float middle, float width) {
		ui.canvas().box(x, middle - 2, 4, 4, 2, color(mod.state()));
		String label = busy ? "Working on it" : mod.update() != null ? "Update " + mod.update().version() : mod.state().label;
		float end = ui.text(Font.SMALL, label, x + 8, middle, width - 8, mod.update() != null && !busy ? Look.BLUE : Look.MUTED);
		if (mod.update() == null && x + width - end > 24) ui.text(Font.SMALL, mod.item().about().version(), end + 6, middle, x + width - end - 6, Look.FAINT);
	}
}
