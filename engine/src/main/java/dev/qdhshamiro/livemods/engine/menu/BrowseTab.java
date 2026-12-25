package dev.qdhshamiro.livemods.engine.menu;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import dev.qdhshamiro.livemods.engine.menu.Ui.Style;
import dev.qdhshamiro.livemods.engine.source.CurseForge;
import dev.qdhshamiro.livemods.engine.source.Kind;
import dev.qdhshamiro.livemods.engine.source.Project;
import dev.qdhshamiro.livemods.engine.source.Search;
import dev.qdhshamiro.livemods.engine.source.Source;

/** Finds new mods, resource packs and shaders. */
final class BrowseTab implements Tab {
	private static final float CARD_WIDTH = 200;
	private static final float CARD_HEIGHT = 62;
	/** Seconds without a new letter before it asks. */
	private static final float PATIENCE = 0.35f;
	private static final String CURSE_FORGE = "CurseForge";
	private static final List<String> SOURCES = List.of("Modrinth", CURSE_FORGE);
	private static final List<String> KINDS = Stream.of(Kind.values()).map(BrowseTab::label).toList();

	/** What the player looks for. */
	private record Wish(String words, Kind kind, String source) {
	}

	private final Menu menu;
	private final Desk desk;
	private final TextBox words = new TextBox();
	private Kind kind = Kind.MOD;
	private String source = "Modrinth";
	private Wish asked;
	private Wish wish;
	private float since;
	private final List<Project> found = new ArrayList<>();
	private long total;
	private int skip;
	private boolean loading;
	private String problem = "";

	BrowseTab(Menu menu) {
		this.menu = menu;
		desk = menu.desk();
	}

	@Override
	public String title() {
		return "Browse";
	}

	@Override
	public Icon icon() {
		return Icon.BROWSE;
	}

	@Override
	public void opened() {
		desk.askForProjects();
	}

	void look(String text, Kind what) {
		words.set(text);
		kind = what;
		source = "Modrinth";
	}

	private static String label(Kind kind) {
		return switch (kind) {
			case MOD -> "Mods";
			case RESOURCE_PACK -> "Resource packs";
			case SHADER -> "Shaders";
		};
	}

	@Override
	public void draw(Ui ui, Area area) {
		Area field = area.withoutRight(ui.chipsWidth(SOURCES) + Look.GAP);
		boolean narrow = field.width() < Menu.FIELD;
		if (narrow) field = area;
		boolean entered = ui.field("field:browse", new Area(field.x(), field.y(), field.width(), Look.ROW), words, Icon.SEARCH, "Search, or paste a link", false, true);
		if (narrow) area = area.withoutTop(Look.ROW + Look.GAP);
		ui.chips("source", narrow ? area.x() + ui.chipsWidth(SOURCES) : area.right(), area.y(), SOURCES, SOURCES.indexOf(source), chosen -> source = SOURCES.get(chosen));
		float y = area.y() + Look.ROW + Look.GAP;
		float x = area.x() + ui.chipsWidth(KINDS);
		ui.chips("kind", x, y, KINDS, kind.ordinal(), chosen -> kind = Kind.values()[chosen]);
		if (total > 0) {
			String count = String.format(Locale.ROOT, "%,d for Minecraft %s", total, desk.game().version());
			if (x + ui.width(Font.SMALL, count) + 8 < area.right()) ui.text(Font.SMALL, count, area.right() - ui.width(Font.SMALL, count), y + Look.ROW / 2, Look.FAINT);
		}
		Area list = area.withoutTop(2 * (Look.ROW + Look.GAP) + 2);
		if (source.equals(CURSE_FORGE) && desk.settings().curseForgeKey().isEmpty()) {
			withoutKey(ui, list);
			return;
		}
		follow(ui, entered);
		if (!problem.isEmpty()) problem(ui, list);
		else if (found.isEmpty()) ui.text(Font.BODY, loading || asked == null ? "Looking" : "Nothing found", list.x(), list.y() + 10, Look.MUTED);
		else cards(ui, list);
	}

	/** Asks when the player has stopped typing. */
	private void follow(Ui ui, boolean now) {
		Wish current = new Wish(words.text().strip(), kind, source);
		if (!current.equals(wish)) {
			since = wish != null && !wish.words().equals(current.words()) ? ui.time() + PATIENCE : ui.time();
			wish = current;
		}
		if (current.equals(asked) || !now && ui.time() < since) return;
		asked = current;
		found.clear();
		total = 0;
		skip = 0;
		problem = "";
		ui.top("browse");
		more();
	}

	private void more() {
		Wish question = asked;
		loading = true;
		int from = skip;
		desk.ask(() -> page(question, from), page -> {
			if (question != asked) return;
			loading = false;
			skip += Search.PAGE;
			total = page.total();
			found.addAll(page.projects());
		}, reason -> {
			if (question != asked) return;
			loading = false;
			problem = reason;
		});
	}

	private Project.Page page(Wish question, int from) throws IOException {
		if (question.words().contains("://") || question.words().matches("(www\\.)?(github|modrinth|curseforge)\\.com/.*")) {
			for (Source one : desk.sources()) {
				Optional<Project> project = one.open(question.words());
				if (project.isPresent()) return new Project.Page(List.of(project.get()), 1);
			}
			throw new IOException("Only links to Modrinth, GitHub and, with a key, CurseForge work here");
		}
		Source asked = desk.sources().stream().filter(one -> one.name().equals(question.source())).findFirst().orElseThrow();
		return asked.search(new Search(question.words(), question.kind(), desk.game().version(), from));
	}

	private void problem(Ui ui, Area area) {
		List<String> lines = ui.wrap(Font.BODY, problem, area.width(), 3);
		for (int i = 0; i < lines.size(); i++) ui.text(Font.BODY, lines.get(i), area.x(), area.y() + 10 + i * 11, Look.MUTED);
		if (ui.button("again", area.x(), area.y() + 18 + lines.size() * 11, Icon.UPDATE, "Try again", Style.NORMAL)) asked = null;
	}

	private void withoutKey(Ui ui, Area area) {
		String text = "CurseForge only answers with a key of your own. It is free, and you can put it in the settings. Without one, search in the browser and drop the file onto this window.";
		List<String> lines = ui.wrap(Font.BODY, text, Math.min(area.width(), 330), 6);
		for (int i = 0; i < lines.size(); i++) ui.text(Font.BODY, lines.get(i), area.x(), area.y() + 10 + i * 11, Look.MUTED);
		float y = area.y() + 20 + lines.size() * 11;
		if (ui.button("curse/browser", area.x(), y, Icon.LINK, "Search in the browser", Style.MAIN)) desk.browse(CurseForge.inBrowser(new Search(words.text(), kind, desk.game().version(), 0)));
		if (ui.button("curse/settings", area.x() + ui.buttonWidth(Icon.LINK, "Search in the browser") + 4, y, Icon.SETTINGS, "Add a key", Style.NORMAL)) menu.settings();
	}

	private void cards(Ui ui, Area area) {
		int columns = Math.max(1, (int) ((area.width() + Look.GAP) / (CARD_WIDTH + Look.GAP)));
		float width = (area.width() - (columns - 1) * Look.GAP) / columns;
		int rows = (found.size() + columns - 1) / columns;
		boolean hasMore = skip < total;
		float top = ui.scroll("browse", area, rows * (CARD_HEIGHT + Look.GAP) + (hasMore ? 14 : -Look.GAP));
		for (int i = 0; i < found.size(); i++) {
			Area card = new Area(area.x() + i % columns * (width + Look.GAP), top + i / columns * (CARD_HEIGHT + Look.GAP), width, CARD_HEIGHT);
			if (Ui.isVisible(area, card.y(), card.height())) card(ui, card, found.get(i));
		}
		float end = top + rows * (CARD_HEIGHT + Look.GAP);
		if (hasMore) menu.dots(ui, area.x() + area.width() / 2 - 8, end + 6);
		ui.unclip();
		if (hasMore && !loading && Ui.isNear(area, end)) more();
	}

	private void card(Ui ui, Area card, Project project) {
		String id = "project:" + project.source() + project.id();
		boolean installed = desk.has(project);
		boolean busy = desk.isBusy(project.id());
		String label = installed ? "Installed" : "Install";
		float width = ui.buttonWidth(installed ? Icon.CHECK : null, label);
		Area button = new Area(card.right() - width - 7, card.y() + 7, width, Look.ROW - 2);
		if (busy) menu.dots(ui, button.right() - 18, button.middle());
		boolean install = !busy && !installed && ui.press(id + "/install", button);
		if (install) desk.install(project, null);
		else if (ui.press(id, card)) menu.show(new ProjectDetails(menu, project));

		float hover = ui.move(id + "/hover", ui.hovers(card));
		ui.frame(id, card, Look.RADIUS + 1, Look.mix(Look.CARD, Look.LINE, hover), Look.mix(Look.CARD, Look.CARD_HOVER, hover));
		menu.icon(ui, project, card.x() + 7, card.y() + 7, 28);
		float x = card.x() + 41;
		float room = (busy ? button.right() - 24 : button.x() - 6) - x;
		ui.text(Font.BOLD, project.name(), x, card.y() + 14, room, Look.TEXT);
		about(ui, project, x, card.y() + 26, room);
		List<String> lines = ui.wrap(Font.SMALL, project.summary(), card.width() - 14, 2);
		for (int i = 0; i < lines.size(); i++) ui.text(Font.SMALL, lines.get(i), card.x() + 7, card.y() + 43 + i * 9.5f, Look.MUTED);
		if (busy) {
			menu.dots(ui, button.right() - 18, button.middle());
		} else if (installed) {
			ui.icon(Icon.CHECK, button.x() + 8, button.middle(), Look.GREEN);
			ui.text(Font.BODY, label, button.x() + 21, button.middle(), Look.MUTED);
		} else {
			float bright = ui.move(id + "/button", ui.hovers(button));
			if (ui.hasFocus(id + "/install")) ui.box(button.inset(-1), Look.RADIUS + 1, Look.BLUE);
			ui.box(button, Look.RADIUS, Look.mix(0xFF23402F, Look.GREEN, bright));
			ui.text(Font.BODY, label, button.x() + 8, button.middle(), Look.mix(0xFF8FEBB4, Look.GREEN_DARK, bright));
		}
	}

	/** Who made it and how many use it. */
	static void about(Ui ui, Project project, float x, float middle, float width) {
		float end = project.author().isEmpty() ? x - 7 : ui.text(Font.SMALL, "by " + project.author(), x, middle, width, Look.MUTED);
		float room = x + width - end - 7;
		if (project.downloads() > 0 && room > 40) ui.text(Font.SMALL, count(project.downloads()) + " downloads", end + 7, middle, room, Look.FAINT);
	}

	private static String count(long number) {
		if (number < 1000) return Long.toString(number);
		if (number < 1_000_000) return String.format(Locale.ROOT, number < 10_000 ? "%.1fk" : "%.0fk", number / 1e3);
		return String.format(Locale.ROOT, number < 10_000_000 ? "%.1fM" : "%.0fM", number / 1e6);
	}

	/** @return null if it has none */
	static byte[] picture(Desk desk, URI icon) throws IOException {
		return icon == null ? null : desk.downloads().small(icon);
	}
}
