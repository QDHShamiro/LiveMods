package dev.qdhshamiro.livemods.engine.restart;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** Says now and then that the next game waits, so that a player who is busy does not forget it. */
public final class SwitchReminder {
	private static final long EVERY = TimeUnit.MINUTES.toNanos(3);
	private boolean isSaid;
	private long last;

	/**
	 * Call this again and again while the next game is ready.
	 *
	 * @param isBusy whether a screen is open, the player should not be disturbed then
	 * @param key    the name of the key that switches, empty if it has none
	 * @param now    {@link System#nanoTime}
	 * @return what to tell the player now
	 */
	public Optional<String> say(boolean isBusy, String key, long now) {
		if (isBusy || isSaid && now - last < EVERY) return Optional.empty();
		isSaid = true;
		last = now;
		return Optional.of("The new game is ready. " + (key.isEmpty() ? "Switch now in LiveMods." : "Press " + key + " to switch."));
	}

	/** For another next game, which is news again. */
	public void reset() {
		isSaid = false;
	}
}
