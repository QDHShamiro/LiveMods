package dev.qdhshamiro.livemods.engine.menu;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

import dev.qdhshamiro.livemods.engine.source.Kind;

/** What the menu asks the game for. */
public interface Game {
	/**
	 * A resource pack or shader the player has.
	 *
	 * @param id   what the game calls it
	 * @param file null if it came with the game or a mod
	 */
	record Pack(Kind kind, String id, String name, String summary, boolean on, Path file) {
	}

	Path folder();

	/** Of Minecraft. */
	String version();

	/** The thread all of the menu lives on. */
	Executor main();

	/** For files and the internet. */
	Executor background();

	void browse(URI page);

	void open(Path folder);

	String clipboard();

	/** Address of the server the player is on, null if there is none. */
	String server();

	/** A message for a player who does not look at the menu. */
	void tell(String text);

	/** Ends the game and starts it again in the same place. */
	void restart();

	/** What the button for it says. */
	default String restartLabel() {
		return "Restart now";
	}

	/** @return empty if the game cannot use this kind right now, for example shaders without Iris */
	List<Pack> packs(Kind kind);

	/** Whether a mod that uses shaders runs. */
	boolean hasShaders();

	/** Takes effect at once. */
	void turn(Pack pack, boolean on);
}
