package dev.qdhshamiro.livemods.engine.source;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

/** Asks the internet. Only over encrypted connections, and no answer can go on forever. */
final class Web {
	private static final Gson GSON = new Gson();
	private static final int TIMEOUT = 20_000;
	private static final int MOST_HOPS = 5;
	private static final long LONGEST_TEXT = 32 << 20;
	/** Nobody needs to know more about the player. */
	private static final String AGENT = "LiveMods";

	private final String source;
	private final Map<String, String> secrets;
	private final boolean encrypted;

	/** @param secrets headers that only the first address gets to see, no other address it leads to */
	Web(String source, Map<String, String> secrets) {
		this(source, secrets, true);
	}

	/** @param encrypted false only for tests, which bring a server of their own */
	Web(String source, Map<String, String> secrets, boolean encrypted) {
		this.source = source;
		this.secrets = secrets;
		this.encrypted = encrypted;
	}

	/** @return an address with these values behind it */
	static URI with(URI address, Map<String, ?> values) {
		return URI.create(address + "?" + values.entrySet().stream().map(value -> value.getKey() + "=" + encode(value.getValue().toString())).sorted().collect(Collectors.joining("&")));
	}

	static String encode(String text) {
		return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
	}

	/** Some sources give out addresses with spaces and brackets in the name of the file. */
	static URI address(String text) throws IOException {
		StringBuilder clean = new StringBuilder();
		for (byte each : text.strip().getBytes(StandardCharsets.UTF_8)) {
			char letter = (char) (each & 0xff);
			if (letter > ' ' && letter < 127 && "\"<>[]\\^`{|}".indexOf(letter) < 0) clean.append(letter);
			else clean.append(String.format("%%%02X", (int) letter));
		}
		try {
			return new URI(clean.toString().replaceAll("%(?![0-9a-fA-F]{2})", "%25"));
		} catch (URISyntaxException e) {
			throw new IOException("Not an address: " + text, e);
		}
	}

	/** @throws NotFoundException if there is nothing at this address */
	<T> T get(URI address, Class<T> type) throws IOException {
		return json(connect(address, null), type);
	}

	<T> T post(URI address, Object body, Class<T> type) throws IOException {
		return json(connect(address, GSON.toJson(body).getBytes(StandardCharsets.UTF_8)), type);
	}

	private <T> T json(HttpURLConnection connection, Class<T> type) throws IOException {
		ByteArrayOutputStream text = new ByteArrayOutputStream();
		copy(connection, text, LONGEST_TEXT);
		try {
			T answer = GSON.fromJson(text.toString(StandardCharsets.UTF_8), type);
			if (answer != null) return answer;
		} catch (JsonParseException e) {
			throw new IOException(source + " gave an answer that makes no sense", e);
		}
		throw new IOException(source + " gave an empty answer");
	}

	/** @param longest the download fails if there is more */
	void download(URI address, OutputStream to, long longest) throws IOException {
		copy(connect(address, null), to, longest);
	}

	private void copy(HttpURLConnection connection, OutputStream to, long longest) throws IOException {
		try (InputStream in = connection.getInputStream()) {
			byte[] part = new byte[1 << 16];
			long left = longest;
			for (int length = in.read(part); length >= 0; length = in.read(part)) {
				if (Thread.interrupted()) throw new InterruptedIOException("Cancelled");
				left -= length;
				if (left < 0) throw new IOException(source + " sent more than expected");
				to.write(part, 0, length);
			}
		} catch (SocketException | SocketTimeoutException e) {
			throw outOfReach(e);
		} finally {
			connection.disconnect();
		}
	}

	private HttpURLConnection connect(URI address, byte[] body) throws IOException {
		URI at = address;
		for (int hop = 0; hop <= MOST_HOPS; hop++) {
			HttpURLConnection connection;
			int status;
			try {
				connection = open(at, body, hop == 0);
				status = connection.getResponseCode();
			} catch (SocketException | SocketTimeoutException | UnknownHostException e) {
				throw outOfReach(e);
			}
			String next = connection.getHeaderField("Location");
			if (status == HttpURLConnection.HTTP_OK) return connection;
			connection.disconnect();
			if (status / 100 != 3 || next == null || body != null) throw problem(status, connection);
			try {
				at = at.resolve(address(next));
			} catch (IllegalArgumentException e) {
				throw new IOException(source + " leads to nowhere", e);
			}
		}
		throw new IOException(source + " leads in circles");
	}

	private HttpURLConnection open(URI at, byte[] body, boolean isFirst) throws IOException {
		if (encrypted && !"https".equalsIgnoreCase(at.getScheme())) throw new IOException(source + " wants to use a connection that is not encrypted");
		HttpURLConnection connection;
		try {
			connection = (HttpURLConnection) at.toURL().openConnection();
		} catch (IllegalArgumentException | MalformedURLException e) {
			throw new IOException("Not an address: " + at, e);
		}
		connection.setInstanceFollowRedirects(false);
		connection.setConnectTimeout(TIMEOUT);
		connection.setReadTimeout(TIMEOUT);
		connection.setRequestProperty("User-Agent", AGENT);
		if (isFirst) secrets.forEach(connection::setRequestProperty);
		if (body != null) {
			connection.setDoOutput(true);
			connection.setRequestProperty("Content-Type", "application/json");
			try (OutputStream out = connection.getOutputStream()) {
				out.write(body);
			}
		}
		return connection;
	}

	private IOException outOfReach(IOException cause) {
		return new IOException(source + " is out of reach, are you online?", cause);
	}

	private IOException problem(int status, HttpURLConnection connection) {
		if (status == HttpURLConnection.HTTP_NOT_FOUND) return new NotFoundException(source + " does not know this");
		if (status == 429 || "0".equals(connection.getHeaderField("X-RateLimit-Remaining"))) return new IOException(source + " was asked too often, try again later");
		if (status == HttpURLConnection.HTTP_UNAUTHORIZED || status == HttpURLConnection.HTTP_FORBIDDEN) {
			return new IOException(source + (secrets.isEmpty() ? " does not allow this" : " does not accept the key"));
		}
		return new IOException(source + " has a problem, it answered " + status);
	}
}
