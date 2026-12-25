package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** A place mods come from. Every call asks the internet and waits, so none of them belongs on the main thread of the game. */
public interface Source {
	String name();

	Project.Page search(Search search) throws IOException;

	/** @return empty if this is no link to a project here */
	Optional<Project> open(String link) throws IOException;

	/**
	 * @param game version of Minecraft
	 * @return what runs with it, the best guess first
	 */
	List<Release> releases(Project project, String game) throws IOException;

	/** @return empty if nothing there runs with this version of Minecraft */
	Optional<Release> release(Release.Need need, String game) throws IOException;
}
