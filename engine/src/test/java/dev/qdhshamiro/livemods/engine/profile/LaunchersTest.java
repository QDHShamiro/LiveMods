package dev.qdhshamiro.livemods.engine.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LaunchersTest {
	@TempDir
	Path temp;

	private void jar(String path) throws IOException {
		Path file = temp.resolve(path);
		Files.createDirectories(file.getParent());
		Files.createFile(file);
	}

	@Test
	void findsTheProfilesOfOtherLaunchersButNotThisOne() throws IOException {
		jar("app/ModrinthApp/profiles/PvP/mods/a.jar");
		jar("app/ModrinthApp/profiles/PvP/mods/b.jar.disabled");
		jar("app/ModrinthApp/profiles/Empty/mods/readme.txt");
		jar("app/PrismLauncher/instances/Build/.minecraft/mods/a.jar");
		jar("app/.minecraft/mods/a.jar");
		jar("elsewhere/profiles/Running/mods/a.jar");
		jar("elsewhere/profiles/Beside/mods/a.jar");
		List<Launchers.Found> found = Launchers.find(temp.resolve("elsewhere/profiles/Running"), List.of(temp.resolve("app"), temp.resolve("app"), temp.resolve("nowhere")));
		assertEquals(List.of("Beside", "Build", "Minecraft Launcher", "PvP"), found.stream().map(Launchers.Found::name).toList());
		assertEquals(1, found.get(3).count());
	}
}
