package dev.qdhshamiro.livemods.engine.source;

/**
 * @param words empty for the most popular projects
 * @param game  version of Minecraft
 * @param skip  how many results were shown before
 */
public record Search(String words, Kind kind, String game, int skip) {
	/** Results in one answer. */
	public static final int PAGE = 20;
}
