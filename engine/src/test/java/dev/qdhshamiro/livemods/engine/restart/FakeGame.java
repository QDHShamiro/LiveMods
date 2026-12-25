package dev.qdhshamiro.livemods.engine.restart;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/** Crashes while a jar called {@code bad.jar} is there, otherwise says that it is ready. */
public final class FakeGame {
	private FakeGame() {
	}

	public static void main(String[] args) throws Exception {
		Path mods = Path.of("mods");
		boolean bad = Files.exists(mods.resolve("bad.jar"));
		Files.write(Path.of("starts.txt"), List.of((bad ? "crash " : "fine ") + String.join(" ", args)), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		if (bad) System.exit(1);
		Files.writeString(Path.of("running.txt"), String.valueOf(ProcessHandle.current().pid()));
		new QuickRestart(Path.of("")).ready();
		Thread.sleep(1000);
	}
}
