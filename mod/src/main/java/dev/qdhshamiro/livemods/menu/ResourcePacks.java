package dev.qdhshamiro.livemods.menu;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionModel.Entry;

import dev.qdhshamiro.livemods.engine.menu.Game.Pack;
import dev.qdhshamiro.livemods.engine.source.Kind;

/** Does what the screen for resource packs does, without the screen. */
final class ResourcePacks {
	/** How the game starts the id of a pack from the folder. */
	private static final String FILE = "file/";

	private final Minecraft client;
	private FileTime seen;

	ResourcePacks(Minecraft client) {
		this.client = client;
	}

	private PackSelectionModel model() {
		//? if >=1.21.9
		return new PackSelectionModel(entry -> {
		//? else
		//return new PackSelectionModel(() -> {
		}, pack -> null, client.getResourcePackRepository(), client.options::updateResourcePacks);
	}

	/** Those the player can turn on and off. */
	List<Pack> all() {
		look();
		PackSelectionModel model = model();
		return Stream.concat(model.getSelected(), model.getUnselected()).filter(entry -> !entry.isRequired() && !entry.isFixedPosition()).map(this::pack).toList();
	}

	private Pack pack(Entry entry) {
		String summary = entry.getDescription().getString();
		if (!entry.getCompatibility().isCompatible()) summary = entry.getCompatibility().getDescription().getString() + " " + summary;
		Path file = entry.getId().startsWith(FILE) ? folder().resolve(entry.getId().substring(FILE.length())) : null;
		return new Pack(Kind.RESOURCE_PACK, entry.getId(), entry.getTitle().getString(), summary, entry.isSelected(), file);
	}

	void turn(String id, boolean on) {
		look();
		PackSelectionModel model = model();
		(on ? model.getUnselected() : model.getSelected()).filter(entry -> entry.getId().equals(id)).findFirst().ifPresent(entry -> {
			if (on) entry.select();
			else entry.unselect();
			model.commit();
		});
	}

	private Path folder() {
		return client.getResourcePackDirectory().toAbsolutePath().normalize();
	}

	/** The game opens every file for this, so only after something came or went. */
	private void look() {
		FileTime now = changed(folder());
		if (now.equals(seen)) return;
		seen = now;
		client.getResourcePackRepository().reload();
	}

	static FileTime changed(Path folder) {
		try {
			return Files.getLastModifiedTime(folder);
		} catch (IOException e) {
			return FileTime.fromMillis(0); // there is no folder yet
		}
	}
}
