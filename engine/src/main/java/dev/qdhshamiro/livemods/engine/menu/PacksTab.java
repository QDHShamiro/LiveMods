package dev.qdhshamiro.livemods.engine.menu;

import java.util.List;

import dev.qdhshamiro.livemods.engine.menu.Game.Pack;
import dev.qdhshamiro.livemods.engine.menu.Ui.Style;
import dev.qdhshamiro.livemods.engine.source.Kind;

/** Resource packs and shaders the player has. */
final class PacksTab implements Tab {
	private static final float ROW = 32;
	private static final List<String> KINDS = List.of("Resource packs", "Shaders");
	/** Seconds until it looks into the folders again. */
	private static final float FRESH = 2;

	private final Menu menu;
	private final Desk desk;
	private Kind kind = Kind.RESOURCE_PACK;
	private List<Pack> packs = List.of();
	private float next;

	PacksTab(Menu menu) {
		this.menu = menu;
		desk = menu.desk();
	}

	@Override
	public String title() {
		return "Packs";
	}

	@Override
	public Icon icon() {
		return Icon.PACKS;
	}

	@Override
	public void opened() {
		next = 0;
	}

	@Override
	public void draw(Ui ui, Area area) {
		ui.chips("packs", area.x() + ui.chipsWidth(KINDS), area.y(), KINDS, kind == Kind.SHADER ? 1 : 0, chosen -> {
			kind = chosen == 1 ? Kind.SHADER : Kind.RESOURCE_PACK;
			next = 0;
		});
		if (area.width() < ui.chipsWidth(KINDS) + 100) area = area.withoutTop(Look.ROW + Look.GAP);
		float x = area.right() - ui.buttonWidth(Icon.BROWSE, "Find more");
		if (ui.button("packs/more", x, area.y(), Icon.BROWSE, "Find more", Style.NORMAL)) menu.browse(kind);
		if (ui.iconButton("packs/folder", x - Look.ROW - 4, area.y(), Icon.FOLDER, "Open the folder")) desk.game().open(desk.game().folder().resolve(PackFile.folder(kind)));
		if (ui.time() >= next || next == 0) {
			packs = desk.game().packs(kind);
			next = ui.time() + FRESH;
		}
		Area list = area.withoutTop(Look.ROW + Look.GAP + 2);
		if (packs.isEmpty()) empty(ui, list);
		else rows(ui, list);
	}

	private void empty(Ui ui, Area area) {
		boolean needsIris = kind == Kind.SHADER && !desk.game().hasShaders();
		ui.text(Font.BODY, needsIris ? "Shaders need the mod Iris." : "Nothing here yet. Drop a file onto this window, or find one.", area.x(), area.y() + 10, area.width(), Look.MUTED);
		if (needsIris && ui.button("packs/iris", area.x(), area.y() + 22, Icon.SEARCH, "Find Iris", Style.MAIN)) menu.browse("Iris");
	}

	private void rows(Ui ui, Area area) {
		float top = ui.scroll("packs", area, packs.size() * (ROW + 4) - 4);
		for (int i = 0; i < packs.size(); i++) {
			Pack pack = packs.get(i);
			Area row = new Area(area.x(), top + i * (ROW + 4), area.width(), ROW);
			if (!Ui.isVisible(area, row.y(), ROW)) continue;
			String id = "pack:" + pack.id();
			if (ui.press(id, row)) {
				desk.turn(pack, !pack.on());
				next = 0;
			}
			float hover = ui.move(id + "/hover", ui.hovers(row));
			ui.frame(id, row, Look.RADIUS + 1, Look.mix(Look.CARD, Look.LINE, hover), Look.mix(Look.CARD, Look.CARD_HOVER, hover));
			float room = row.width() - Ui.SWITCH_WIDTH - 30;
			boolean plain = pack.summary().isBlank();
			ui.text(Font.BOLD, pack.name(), row.x() + 9, plain ? row.middle() : row.y() + 11, room, Look.TEXT);
			if (!plain) ui.text(Font.SMALL, pack.summary(), row.x() + 9, row.y() + 22, room, Look.MUTED);
			ui.drawSwitch(id, row.right() - 9 - Ui.SWITCH_WIDTH, row.middle(), pack.on(), hover);
		}
		ui.unclip();
	}
}
