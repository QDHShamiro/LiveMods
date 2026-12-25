package dev.qdhshamiro.livemods.engine.menu;

/** Something in front of the page. A click next to it or Escape closes it. */
interface Dialog {
	/** Asked in every frame, because the content can grow. */
	float height(Ui ui, float width);

	void draw(Ui ui, Area area);
}
