package dev.qdhshamiro.livemods.part;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.HashMap;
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
//? if >=1.21.9
import dev.qdhshamiro.livemods.mixin.KeyCategoryAccess;
import dev.qdhshamiro.livemods.mixin.OptionsAccess;

/** Keys of switched off mods stay in the options, so the choice of the player is not lost, but pressing them does nothing. */
public final class KeyPart implements SwitchBoard.Part {
	private static final String SAVED = "key_";
	/** What the player had chosen for the keys of a replaced mod. {@code options.txt} forgets them once it is saved. */
	private static final Map<String, String> LEFT = new HashMap<>();

	/** What a key can do while LiveMods is there. */
	public interface Releasable {
		void livemods$release();
	}

	@Override
	public String name() {
		return "keys";
	}

	@Override
	public void joined(BitSet gates) {
		addNew();
	}

	/** The keys of new mods are missing in the options, and nobody has asked for what the player once chose for them. */
	static void addNew() {
		Options options = Minecraft.getInstance().options;
		Set<KeyMapping> known = Set.copyOf(List.of(options.keyMappings));
		Map<String, String> before = new HashMap<>(LEFT);
		LEFT.clear();
		KeyMapping[] keys = KeyBindingRegistryImpl.process(options.keyMappings);
		if (keys.length == options.keyMappings.length) return;
		((OptionsAccess) options).livemods$setKeys(keys);
		Map<String, String> chosen = new HashMap<>(chosen(options.getFile().toPath()));
		chosen.putAll(before);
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

	/** Fabric takes no second key with the same name, and the game no second group of keys. */
	@Override
	public void retired(BitSet gates) {
		for (Object field : Insides.fields(KeyBindingRegistryImpl.class, null)) {
			if (field instanceof List<?> registered) registered.removeIf(key -> ModOwners.isFrom(key, gates));
		}
		Options options = Minecraft.getInstance().options;
		Set<KeyMapping> gone = Stream.of(options.keyMappings).filter(key -> ModOwners.isFrom(key, gates)).collect(Collectors.toSet());
		if (gone.isEmpty()) return;
		gone.forEach(key -> LEFT.put(key.getName(), key.saveString()));
		KeyMapping[] stay = Stream.of(options.keyMappings).filter(key -> !gone.contains(key)).toArray(KeyMapping[]::new);
		((OptionsAccess) options).livemods$setKeys(stay);
		//? if >=1.21.9
		forgetGroups(gone, stay);
		KeyMapping.resetMapping();
	}
	//? if >=1.21.9 {

	private static void forgetGroups(Set<KeyMapping> gone, KeyMapping[] stay) {
		Set<KeyMapping.Category> used = Stream.of(stay).map(KeyMapping::getCategory).collect(Collectors.toSet());
		gone.stream().map(KeyMapping::getCategory)
				.filter(group -> !used.contains(group) && !group.id().getNamespace().equals("minecraft"))
				.forEach(KeyCategoryAccess.livemods$order()::remove);
	}
	//?}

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
