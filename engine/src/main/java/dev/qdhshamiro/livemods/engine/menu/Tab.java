package dev.qdhshamiro.livemods.engine.menu;

/** One page of the menu. */
interface Tab {
	String title();

	Icon icon();

	/** The player has come to this page. */
	default void opened() {
	}

	void draw(Ui ui, Area area);
}
