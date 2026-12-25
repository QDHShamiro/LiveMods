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
	//? if <1.19.4
	//private net.minecraft.server.packs.repository.Pack asked;

	ResourcePacks(Minecraft client) {
		this.client = client;
	}

	private PackSelectionModel model() {
		//? if >=1.19.4 {
		//? if >=1.21.9
		return new PackSelectionModel(entry -> {
		//? else
		//return new PackSelectionModel(() -> {
		}, pack -> null, client.getResourcePackRepository(), client.options::updateResourcePacks);
		//?} else {
		/*return new PackSelectionModel(() -> {
		}, pack -> {
			asked = pack;
			return null;
		}, client.getResourcePackRepository(), this::keep);
		*///?}
	}

	/** Before 1.19.4 an entry does not tell its id, it only hands its pack over when asked for the icon. */
	private String id(Entry entry) {
		//? if >=1.19.4 {
		return entry.getId();
		//?} else {
		/*entry.getIconTexture();
		return asked.getId();
		*///?}
	}

	//? if <1.19.4 {
	/*// What the screen for resource packs does with a new choice, the game has no method of its own for it yet.
	private void keep(net.minecraft.server.packs.repository.PackRepository repository) {
		List<String> before = List.copyOf(client.options.resourcePacks);
		client.options.resourcePacks.clear();
		client.options.incompatibleResourcePacks.clear();
		for (net.minecraft.server.packs.repository.Pack pack : repository.getSelectedPacks()) {
			if (pack.isFixedPosition()) continue;
			client.options.resourcePacks.add(pack.getId());
			if (!pack.getCompatibility().isCompatible()) client.options.incompatibleResourcePacks.add(pack.getId());
		}
		client.options.save();
		if (!before.equals(client.options.resourcePacks)) client.reloadResourcePacks();
	}
	*///?}

	/** Those the player can turn on and off. */
	List<Pack> all() {
		look();
		PackSelectionModel model = model();
		return Stream.concat(model.getSelected(), model.getUnselected()).filter(entry -> !entry.isRequired() && !entry.isFixedPosition()).map(this::pack).toList();
	}

	private Pack pack(Entry entry) {
		String summary = entry.getDescription().getString();
		if (!entry.getCompatibility().isCompatible()) summary = entry.getCompatibility().getDescription().getString() + " " + summary;
		String id = id(entry);
		Path file = id.startsWith(FILE) ? folder().resolve(id.substring(FILE.length())) : null;
		return new Pack(Kind.RESOURCE_PACK, id, entry.getTitle().getString(), summary, entry.isSelected(), file);
	}

	void turn(String id, boolean on) {
		look();
		PackSelectionModel model = model();
		(on ? model.getUnselected() : model.getSelected()).filter(entry -> id(entry).equals(id)).findFirst().ifPresent(entry -> {
			if (on) entry.select();
			else entry.unselect();
			model.commit();
		});
	}

	private Path folder() {
		//? if >=1.19.3
		return client.getResourcePackDirectory().toAbsolutePath().normalize();
		//? else
		//return client.getResourcePackDirectory().toPath().toAbsolutePath().normalize();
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
