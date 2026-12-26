package dev.qdhshamiro.livemods.engine.restart;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class SwitchReminderTest {
	private static final Optional<String> PRESS = Optional.of("The new game is ready. Press F9 to switch.");

	@Test
	void saysItAgainEveryFewMinutesButNeverOverAScreen() {
		SwitchReminder reminder = new SwitchReminder();
		assertEquals(Optional.empty(), reminder.say(true, "F9", 0));
		assertEquals(PRESS, reminder.say(false, "F9", minutes(1)));
		assertEquals(Optional.empty(), reminder.say(false, "F9", minutes(2)));
		assertEquals(Optional.empty(), reminder.say(true, "F9", minutes(5)));
		assertEquals(PRESS, reminder.say(false, "F9", minutes(5)));
		reminder.reset();
		assertEquals(Optional.of("The new game is ready. Switch now in LiveMods."), reminder.say(false, "", minutes(5)));
	}

	private static long minutes(int minutes) {
		return TimeUnit.MINUTES.toNanos(minutes);
	}
}
