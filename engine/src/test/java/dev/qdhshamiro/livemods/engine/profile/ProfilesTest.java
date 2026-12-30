package dev.qdhshamiro.livemods.engine.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.qdhshamiro.livemods.engine.profile.Profiles.Origin;
import dev.qdhshamiro.livemods.engine.profile.Profiles.Profile;

class ProfilesTest {
	private static final Profile NOW = new Profile("", Set.of("minimap"), Set.of("freelook"), Set.of());

	@TempDir
	Path game;

	@Test
	void goesOnWithItsServerAndBackAfterwards() throws IOException {
		Profiles profiles = new Profiles(game);
		profiles.save("PvP", Set.of("freelook"), Set.of("minimap"), Map.of());
		profiles.save("Build", Set.of("litematica"), Set.of(), Map.of());
		profiles.setServer("PvP", "MC.Example.net:25565", true);
		assertTrue(profiles.joins("other.net", NOW).isEmpty());
		assertTrue(profiles.leaves().isEmpty());
		assertEquals("PvP", profiles.joins("mc.example.net.", NOW).orElseThrow().name());

		Profiles afterACrash = new Profiles(game);
		assertEquals(NOW, afterACrash.leaves().orElseThrow());
		assertTrue(afterACrash.leaves().isEmpty());
		assertTrue(new Profiles(game).leaves().isEmpty());
	}

	@Test
	void whatWasBeforeSurvivesASecondServer() throws IOException {
		Profiles profiles = new Profiles(game);
		profiles.save("PvP", Set.of("freelook"), Set.of("minimap"), Map.of());
		profiles.setServer("PvP", "a.net", true);
		profiles.joins("a.net", NOW);
		profiles.joins("a.net", profiles.all().get(0));
		assertEquals(NOW, profiles.leaves().orElseThrow());
	}

	@Test
	void aServerHasOneProfile() throws IOException {
		Profiles profiles = new Profiles(game);
		profiles.save("a", Set.of(), Set.of(), Map.of());
		profiles.save("b", Set.of(), Set.of(), Map.of());
		profiles.setServer("a", "x.net", true);
		profiles.setServer("b", "x.net", true);
		profiles.save("b", Set.of("new"), Set.of(), Map.of());
		assertEquals(List.of(new Profile("a", Set.of(), Set.of(), Set.of()), new Profile("b", Set.of("new"), Set.of(), Set.of("x.net"))), new Profiles(game).all());
		profiles.setServer("b", "x.net:25565", false);
		assertTrue(profiles.joins("x.net", NOW).isEmpty());
		profiles.delete("a");
		assertEquals(List.of("b"), new Profiles(game).all().stream().map(Profile::name).toList());
	}

	@Test
	void knowsWhereItsModsComeFrom() throws IOException {
		Profiles profiles = new Profiles(game);
		profiles.save("a", Set.of("x", "y"), Set.of("z"), Map.of("x", new Origin("1", "x.jar"), "y", new Origin("2", "y.jar")));
		profiles.know("a", Map.of("x", "1", "y", "3", "z", "4"));
		profiles.know("gone", Map.of("x", "1"));
		assertEquals(Map.of("x", new Origin("1", "x.jar"), "y", new Origin("3", null)), new Profiles(game).all().get(0).origins());
	}

	@Test
	void readsAFileFromBeforeThereWereOrigins() throws IOException {
		Files.writeString(Files.createDirectories(game.resolve("livemods")).resolve("profiles.json"), "{\"profiles\":[{\"name\":\"x\",\"on\":[\"a\"],\"off\":[],\"servers\":[]}]}");
		assertEquals(List.of(new Profile("x", Set.of("a"), Set.of(), Set.of())), new Profiles(game).all());
	}

	@Test
	void aBrokenFileDoesNotStopTheGame() throws IOException {
		for (String broken : List.of("", "{", "{\"profiles\":[null]}", "{\"profiles\":[{\"name\":\"x\"}]}", "[]")) {
			Files.writeString(Files.createDirectories(game.resolve("livemods")).resolve("profiles.json"), broken);
			assertEquals(List.of(), new Profiles(game).all());
		}
	}
}
