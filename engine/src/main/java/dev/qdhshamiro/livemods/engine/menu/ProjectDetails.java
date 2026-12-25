package dev.qdhshamiro.livemods.engine.menu;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import dev.qdhshamiro.livemods.engine.menu.Ui.Style;
import dev.qdhshamiro.livemods.engine.source.Project;
import dev.qdhshamiro.livemods.engine.source.Release;
import dev.qdhshamiro.livemods.engine.source.Release.Channel;

/** One project from the internet with its versions. */
final class ProjectDetails implements Dialog {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ROOT).withZone(ZoneId.systemDefault());
	private static final float ROW = 22;
	private static final int MOST_ROWS = 6;

	private final Menu menu;
	private final Desk desk;
	private final Project project;
	private List<Release> releases;
	private Release best;
	private String problem = "";

	ProjectDetails(Menu menu, Project project) {
		this.menu = menu;
		desk = menu.desk();
		this.project = project;
		desk.releases(project, found -> {
			releases = found;
			best = Release.best(found).orElse(null);
		}, reason -> problem = reason);
	}

	private List<String> summary(Ui ui, float width) {
		return ui.wrap(Font.BODY, project.summary(), width, 4);
	}

	private int rows() {
		return releases == null ? 1 : Math.max(1, Math.min(MOST_ROWS, releases.size()));
	}

	@Override
	public float height(Ui ui, float width) {
		return 40 + 10 + summary(ui, width).size() * 11 + 10 + rows() * ROW + 10 + Look.ROW;
	}

	@Override
	public void draw(Ui ui, Area area) {
		menu.icon(ui, project, area.x(), area.y(), 40);
		float x = area.x() + 50;
		ui.text(Font.TITLE, project.name(), x, area.y() + 9, area.right() - x, Look.TEXT);
		BrowseTab.about(ui, project, x, area.y() + 23, area.right() - x);
		ui.text(Font.SMALL, "on " + project.source(), x, area.y() + 33, area.right() - x, Look.FAINT);
		float y = area.y() + 50;
		for (String line : summary(ui, area.width())) {
			ui.text(Font.BODY, line, area.x(), y + 5.5f, Look.TEXT);
			y += 11;
		}
		y += 10;
		if (releases == null || releases.isEmpty()) {
			String text = !problem.isEmpty() ? problem : releases == null ? "Looking for versions" : "Nothing for Minecraft " + desk.game().version();
			ui.text(Font.BODY, text, area.x(), y + ROW / 2, area.width(), Look.MUTED);
		} else {
			versions(ui, new Area(area.x(), y, area.width(), Math.min(rows() * ROW, area.bottom() - Look.ROW - 6 - y)));
		}
		y = area.bottom() - Look.ROW;
		if (ui.button("project/page", area.x(), y, Icon.LINK, "Open page", Style.QUIET)) desk.browse(project.page());
		float width = ui.buttonWidth(null, "Close");
		if (ui.button("project/close", area.right() - width, y, null, "Close", Style.NORMAL)) menu.close();
	}

	private void versions(Ui ui, Area area) {
		float top = ui.scroll("versions", area, releases.size() * ROW);
		for (int i = 0; i < releases.size(); i++) {
			Release release = releases.get(i);
			Area row = new Area(area.x(), top + i * ROW, area.width(), ROW);
			if (!Ui.isVisible(area, row.y(), ROW)) continue;
			if (i > 0) ui.canvas().box(row.x(), row.y(), row.width(), 0.5f, 0, Look.LINE);
			float width = ui.buttonWidth(null, "Install");
			float right = row.right() - width - 6;
			String date = (release.channel() == Channel.RELEASE ? "" : release.channel().name().toLowerCase(Locale.ROOT) + "  ") + DATE.format(release.date());
			float dateAt = right - ui.width(Font.SMALL, date);
			ui.text(Font.SMALL, date, dateAt, row.middle(), release.channel() == Channel.RELEASE ? Look.FAINT : Look.AMBER);
			ui.text(Font.BODY, release.version().isBlank() ? release.file() : release.version(), row.x(), row.middle(), dateAt - row.x() - 8, Look.TEXT);
			if (ui.button("version:" + release.file(), new Area(row.right() - width, row.y() + 3, width, ROW - 6), null, "Install", release == best ? Style.MAIN : Style.NORMAL)) {
				desk.install(project, release);
				menu.close();
			}
		}
		ui.unclip();
	}
}
