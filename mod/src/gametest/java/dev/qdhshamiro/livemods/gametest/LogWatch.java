package dev.qdhshamiro.livemods.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Collects errors from the log of the game. */
final class LogWatch extends AbstractAppender implements AutoCloseable {
	/** The game says this about the block entities of every mod, at a normal start as well. */
	private static final String NO_FIXER = "No data fixer registered for ";
	/** The computer of the test has no cursors. The game writes it in three messages. */
	private static final String NO_CURSOR = "Standard cursor shape unavailable";
	private final List<String> errors = new CopyOnWriteArrayList<>();

	LogWatch() {
		super("livemods-gametest", null, null, true, Property.EMPTY_ARRAY);
		start();
		((Logger) LogManager.getRootLogger()).addAppender(this);
	}

	@Override
	public void append(LogEvent event) {
		// the game only warns when it cannot read its data again, and then no mod gets any
		if (!event.getLevel().isMoreSpecificThan(Level.ERROR) && !event.getMessage().getFormattedMessage().equals("Failed to execute reload")) return;
		Throwable thrown = event.getThrown();
		errors.add(event.getLoggerName() + ": " + event.getMessage().getFormattedMessage() + (thrown == null ? "" : " | " + like(thrown)));
	}

	/** Like the log writes it, so that it can be compared with what a game has complained about before. */
	private static String like(Throwable thrown) {
		String message = thrown.getLocalizedMessage();
		return thrown.getClass().getName() + (message == null ? "" : ": " + message.lines().findFirst().orElse(""));
	}

	/** Errors since the last call. */
	List<String> take() {
		List<String> taken = new ArrayList<>(errors);
		taken.removeIf(error -> error.contains(NO_FIXER));
		for (int i = taken.size() - 1; i >= 2; i--) {
			if (!taken.get(i).endsWith(NO_CURSOR) || !taken.get(i - 2).contains("GL ERROR")) continue;
			taken.subList(i - 2, i + 1).clear();
			i -= 2;
		}
		errors.clear();
		return taken;
	}

	@Override
	public void close() {
		((Logger) LogManager.getRootLogger()).removeAppender(this);
		stop();
	}
}
