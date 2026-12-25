package dev.qdhshamiro.livemods.engine.source;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Gets files and makes sure that they are exactly what the source promised. */
public final class Downloads {
	/** Best first. */
	private static final List<String> ALGORITHMS = List.of("SHA-512", "SHA-256", "SHA-1", "MD5");
	private static final Pattern NOT_IN_NAMES = Pattern.compile("[\\x00-\\x1f\\x7f<>:\"|?*]");
	private static final Pattern TAKEN_BY_WINDOWS = Pattern.compile("(?i)(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?");
	private static final int LONGEST_NAME = 120;
	private static final long LARGEST = 1L << 30;
	private static final long LARGEST_ICON = 4 << 20;

	private final Web web;

	public Downloads() {
		this(new Web("The download", Map.of()));
	}

	Downloads(Web web) {
		this.web = web;
	}

	/**
	 * Waits until the file is there. If anything goes wrong, or the thread is interrupted, nothing stays behind.
	 *
	 * @param folder a file with the same name in there is replaced
	 */
	public Path get(Release release, Path folder) throws IOException {
		if (release.download() == null) throw new IOException(release.file() + " can only be downloaded on its page");
		Files.createDirectories(folder);
		Path part = Files.createTempFile(folder, "", ".part");
		try {
			String algorithm = ALGORITHMS.stream().filter(release.hashes()::containsKey).findFirst().orElse(null);
			MessageDigest digest = digest(algorithm == null ? ALGORITHMS.get(0) : algorithm);
			try (OutputStream file = Files.newOutputStream(part); OutputStream out = new DigestOutputStream(file, digest)) {
				web.download(release.download(), out, release.size() > 0 ? release.size() : LARGEST);
			}
			if (release.size() > 0 && Files.size(part) != release.size()) throw new IOException(release.file() + " is not complete");
			if (algorithm != null && !HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(release.hashes().get(algorithm))) {
				throw new IOException(release.file() + " is not the file " + release.source() + " promised");
			}
			return Files.move(part, folder.resolve(release.file()), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(part);
		}
	}

	/** @return the file behind this address, for example an icon */
	public byte[] small(URI address) throws IOException {
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		web.download(address, file, LARGEST_ICON);
		return file.toByteArray();
	}

	private static MessageDigest digest(String algorithm) {
		try {
			return MessageDigest.getInstance(algorithm);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java has them
		}
	}

	/** The name comes from a stranger. It must not lead out of the folder, and Windows has to accept it. */
	static String safeName(String name, Kind kind) {
		String last = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
		String clean = NOT_IN_NAMES.matcher(last).replaceAll("_").replaceFirst("^[. ]+", "");
		if (clean.toLowerCase(Locale.ROOT).endsWith(kind.ending)) clean = clean.substring(0, clean.length() - kind.ending.length());
		clean = clean.substring(0, Math.min(clean.length(), LONGEST_NAME)).replaceFirst("[. ]+$", "");
		if (clean.isEmpty() || TAKEN_BY_WINDOWS.matcher(clean).matches()) clean = kind.modrinth + "-" + clean;
		return clean + kind.ending;
	}
}
