package dev.qdhshamiro.livemods.part;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import dev.qdhshamiro.livemods.mixin.OptionsAccess;

/** Keys of switched off mods stay in the options, so the choice of the player is not lost, but pressing them does nothing. */
public final class KeyPart implements SwitchBoard.Part {
	private static final String SAVED = "key_";

	/** What a key can do while LiveMods is there. */
	public interface Releasable {
		void livemods$release();
	}

	@Override
	public String name() {
		return "keys";
	}

	/** The keys of new mods are missing in the options, and nobody has asked for what the player once chose for them. */
	@Override
	public void joined(BitSet gates) {
		Options options = Minecraft.getInstance().options;
		Set<KeyMapping> known = Set.copyOf(List.of(options.keyMappings));
		KeyMapping[] keys = KeyBindingRegistryImpl.process(options.keyMappings);
		if (keys.length == options.keyMappings.length) return;
		((OptionsAccess) options).livemods$setKeys(keys);
		Map<String, String> chosen = chosen(options.getFile().toPath());
		for (KeyMapping key : keys) {
			String choice = known.contains(key) ? null : chosen.get(key.getName());
			if (choice != null) key.setKey(InputConstants.getKey(choice));
		}
	}

	/** @return what {@code options.txt} says, for each name of a key */
	private static Map<String, String> chosen(Path options) {
		try (Stream<String> lines = Files.lines(options)) {
			return lines.filter(line -> line.startsWith(SAVED) && line.contains(":"))
					.collect(Collectors.toMap(line -> line.substring(SAVED.length(), line.indexOf(':')), line -> line.substring(line.indexOf(':') + 1), (first, second) -> second));
		} catch (NoSuchFileException e) {
			return Map.of();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public void after(BitSet gates, boolean on) {
		boolean changed = false;
		for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
			if (!ModOwners.isFrom(key, gates)) continue;
			((Releasable) key).livemods$release();
			changed = true;
		}
		if (changed) KeyMapping.resetMapping();
	}
}
