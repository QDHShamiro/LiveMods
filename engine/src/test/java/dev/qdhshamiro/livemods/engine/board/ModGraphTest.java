package dev.qdhshamiro.livemods.engine.board;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ModGraphTest {
	private final Set<String> off = new HashSet<>();
	private final ModGraph mods = new ModGraph(List.of(
			new ModNode("fabric-api", Set.of("fabric-api", "fabric"), Set.of(), null, false, true),
			mod("malilib", null, false),
			mod("litematica", null, false, "malilib", "fabric-api"),
			mod("litematica-printer", null, false, "litematica"),
			mod("minihud", null, false, "malilib"),
			mod("own-part", "litematica", false),
			mod("part-of-part", "own-part", false),
			mod("shared-lib", "litematica", true),
			mod("used-lib", "litematica", false),
			mod("alone", null, false, "used-lib")));

	private static ModNode mod(String id, String parent, boolean shared, String... needs) {
		return new ModNode(id, Set.of(id), Set.of(needs), parent, shared, false);
	}

	private Set<String> off(String id) {
		return mods.offWith(id, mod -> !off.contains(mod));
	}

	private Set<String> on(String id) {
		return mods.onWith(id, mod -> !off.contains(mod));
	}

	@Test
	void whatNeedsItGoesOffAsWell() {
		assertEquals(Set.of("malilib", "litematica", "litematica-printer", "minihud", "own-part", "part-of-part"), off("malilib"));
		assertEquals(Set.of("minihud"), off("minihud"));
	}

	@Test
	void librariesInsideStayOnWhileOthersUseThem() {
		assertEquals(Set.of("litematica", "litematica-printer", "own-part", "part-of-part"), off("litematica"));
		off.add("alone");
		assertEquals(Set.of("litematica", "litematica-printer", "own-part", "part-of-part", "used-lib"), off("litematica"));
	}

	@Test
	void whatItNeedsComesBackAsWell() {
		off.addAll(off("malilib"));
		assertEquals(Set.of("litematica-printer", "litematica", "malilib", "own-part", "part-of-part"), on("litematica-printer"));
		assertEquals(Set.of("malilib"), on("malilib"));
	}

	@Test
	void theLoaderMissesMoreThanTheSwitches() {
		assertEquals(Set.of("litematica", "litematica-printer", "own-part", "part-of-part", "used-lib", "alone"), mods.goneWith("litematica"));
		off.addAll(off("malilib"));
		assertEquals(Set.of("malilib", "minihud", "litematica", "litematica-printer", "own-part", "part-of-part", "used-lib", "alone"), mods.goneWith("malilib"));
		assertEquals(Set.of("minihud"), mods.goneWith("minihud"));
	}

	@Test
	void fabricApiNeverMoves() {
		assertEquals(Set.of(), off("fabric-api"));
	}

	@Test
	void jarNamesWithoutVersion() {
		assertEquals("cloth-config", LoadedMods.withoutVersion("cloth-config-21.11.153-fabric.jar"));
		assertEquals("yet_another_config_lib_v3", LoadedMods.withoutVersion("yet_another_config_lib_v3-3.8.2+1.21.11-fabric.jar"));
		assertEquals("placeholder-api", LoadedMods.withoutVersion("placeholder-api.jar"));
	}
}
