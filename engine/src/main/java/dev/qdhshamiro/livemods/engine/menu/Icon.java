package dev.qdhshamiro.livemods.engine.menu;

/** Letters of {@link Font#ICON}, in the order of {@code scripts/fonts.py}. */
enum Icon {
	MODS, BROWSE, PACKS, PROFILES, SETTINGS, SEARCH, UNDO, RESTART, POWER, REMOVE, LINK, CLOSE, ADD, CHECK, LEFT, RIGHT, FOLDER, DOWNLOAD, WARNING, MORE, SERVER,
	UPDATE, INFO, PICTURE, SHADER, SAVE, BUSY, UP;

	final String text = String.valueOf((char) (0xE000 + ordinal()));
}
