package dev.qdhshamiro.livemods.engine.source;

import java.net.URI;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One file of a project.
 *
 * @param file     safe to use as the name of a file
 * @param download null if the author only allows downloads on {@link #page}
 * @param size     in bytes, 0 if unknown
 * @param hashes   in hex, for each algorithm Java knows by this name
 */
public record Release(String source, String project, Kind kind, String version, Channel channel, Instant date, String file, URI download, URI page, long size,
		Map<String, String> hashes, List<Need> needs) {
	static final Comparator<Release> NEWEST_FIRST = Comparator.comparing(Release::date).reversed();

	/** From the safest to the riskiest. */
	public enum Channel {
		RELEASE, BETA, ALPHA
	}

	/**
	 * Another project this one does not run without.
	 *
	 * @param project null if only the release is known
	 * @param release null if any will do
	 */
	public record Need(String project, String release) {
	}

	/** @return the newest one of the safest kind there is */
	public static Optional<Release> best(List<Release> releases) {
		return releases.stream().min(Comparator.comparing(Release::channel).thenComparing(NEWEST_FIRST));
	}
}
