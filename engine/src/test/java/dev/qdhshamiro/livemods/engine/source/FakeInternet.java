package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** A server on this computer that gives prepared answers and remembers the questions. */
final class FakeInternet implements AutoCloseable {
	/** @param key what came in the header for the key, null if nothing did */
	record Question(String method, URI address, String body, String key) {
		/** @return a value behind the address, as the sender wrote it */
		String value(String name) {
			for (String part : address.getQuery().split("&")) if (part.startsWith(name + "=")) return part.substring(name.length() + 1);
			return null;
		}
	}

	private record Answer(int status, byte[] body, Map<String, String> headers) {
	}

	final List<Question> questions = new ArrayList<>();
	private final Map<String, Answer> answers = new HashMap<>();
	private final HttpServer server;

	FakeInternet() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", this::answer);
		server.start();
	}

	URI address(String path) {
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/" + path);
	}

	/** Quotes are written as ' because there are so many of them. */
	void json(String path, String body) {
		put(path, 200, body.replace('\'', '"').getBytes(StandardCharsets.UTF_8), Map.of());
	}

	void put(String path, int status, byte[] body, Map<String, String> headers) {
		answers.put("/" + path, new Answer(status, body, headers));
	}

	Question last() {
		return questions.get(questions.size() - 1);
	}

	private void answer(HttpExchange exchange) throws IOException {
		try (exchange) {
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			questions.add(new Question(exchange.getRequestMethod(), exchange.getRequestURI(), body, exchange.getRequestHeaders().getFirst("x-api-key")));
			Answer answer = answers.getOrDefault(exchange.getRequestURI().getPath(), new Answer(404, new byte[0], Map.of()));
			answer.headers().forEach(exchange.getResponseHeaders()::add);
			exchange.sendResponseHeaders(answer.status(), answer.body().length == 0 ? -1 : answer.body().length);
			exchange.getResponseBody().write(answer.body());
		}
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
