package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.qdhshamiro.livemods.engine.source.Release.Need;

/**
 * A release with everything it needs and that is not there yet.
 *
 * @param releases the one the player wants comes first
 * @param missing  what it needs but the source does not have for this version of Minecraft
 */
public record Basket(List<Release> releases, List<String> missing) {
	/**
	 * @param there projects the player already has
	 * @param game  version of Minecraft
	 */
	public static Basket fill(Source source, Release wanted, Set<String> there, String game) throws IOException {
		List<Release> releases = new ArrayList<>(List.of(wanted));
		List<String> missing = new ArrayList<>();
		Set<String> known = new HashSet<>(there);
		known.add(wanted.project());
		Deque<Need> open = new ArrayDeque<>(wanted.needs());
		while (!open.isEmpty()) {
			Need need = open.poll();
			if (need.project() != null && !known.add(need.project())) continue;
			Optional<Release> found = find(source, need, game);
			if (found.isEmpty()) {
				missing.add(need.project() == null ? need.release() : need.project());
				continue;
			}
			// a need that only names a release tells its project just now
			if (need.project() == null && !known.add(found.get().project())) continue;
			releases.add(found.get());
			open.addAll(found.get().needs());
		}
		return new Basket(List.copyOf(releases), List.copyOf(missing));
	}

	private static Optional<Release> find(Source source, Need need, String game) throws IOException {
		try {
			return source.release(need, game);
		} catch (NotFoundException e) {
			return Optional.empty(); // it was deleted
		}
	}
}
