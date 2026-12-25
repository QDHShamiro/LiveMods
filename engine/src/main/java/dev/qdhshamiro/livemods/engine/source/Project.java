package dev.qdhshamiro.livemods.engine.source;

import java.net.URI;
import java.util.List;

/**
 * @param id     what the source wants to hear in {@link Source#releases}
 * @param author empty if the source does not say
 * @param icon   null if there is none
 * @param page   for the browser
 */
public record Project(String source, String id, Kind kind, String name, String summary, String author, long downloads, URI icon, URI page) {
	/** @param total how many there are on all pages */
	public record Page(List<Project> projects, long total) {
		static final Page EMPTY = new Page(List.of(), 0);
	}
}
