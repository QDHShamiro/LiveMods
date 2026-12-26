package dev.qdhshamiro.livemods.part;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.mojang.logging.LogUtils;

import net.fabricmc.fabric.api.resource.v1.pack.ModPackResources;
import net.fabricmc.fabric.impl.resource.pack.ModPackResourcesUtil;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;
import net.minecraft.util.Util;

import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.LateObjects;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import dev.qdhshamiro.livemods.mixin.ResourceManagerAccess;

/** Languages, pictures and data of new mods. Most of it comes in at once, some needs the loading screen. */
public final class ResourcePart implements SwitchBoard.Part {
	private static final Logger LOG = LogUtils.getLogger();
	/** Vanilla reads these only while it loads, and puts many of them together into big pictures. */
	private static final Pattern ONLY_WHILE_LOADING = Pattern.compile("(atlases|blockstates|equipment|font|items|models|particles|post_effect|shaders|sounds|texts|waypoint_style)/.*|sounds\\.json"
			+ "|textures/(block|item|painting|particle|mob_effect|trims|gui/sprites|map/decorations|environment/celestial"
			+ "|entity/(banner|bed|bell|chest|conduit|decorated_pot|shield|shulker|signs))/.*");
	private static final List<Added> ADDED = new ArrayList<>();

	private record Added(PreparableReloadListener listener, int gate) {
		/** Not if its mod has failed at its start. It can also come from a library that has been on for long. */
		private boolean isWanted(BitSet joined) {
			return gate < 0 || joined.get(gate) || Gates.on(gate);
		}
	}

	/** A mod wants to read its files whenever the game loads. */
	public static void added(PreparableReloadListener listener) {
		if (LiveLoader.isStarting()) ADDED.add(new Added(listener, ModOwners.ofCaller()));
	}

	@Override
	public String name() {
		return "resources";
	}

	@Override
	public void joined(BitSet gates) {
		Set<String> mods = gates.stream().mapToObj(Gates::nameOf).collect(Collectors.toSet());
		List<PreparableReloadListener> listeners = ADDED.stream().filter(added -> added.isWanted(gates)).map(Added::listener).toList();
		ADDED.clear();
		List<String> files = mods.stream().flatMap(mod -> FabricLoader.getInstance().getModContainer(mod).stream()).flatMap(mod -> assets(mod).stream()).toList();
		Minecraft client = Minecraft.getInstance();
		ReloadableResourceManager manager = (ReloadableResourceManager) client.getResourceManager();
		addPacks(manager, mods); // some draw with their own shaders before the loading screen is there
		boolean needsAll = LateObjects.isWaiting(PackRepository.class, gates) || files.stream().anyMatch(file -> needsLoading(file, mods));
		Runnable then = () -> MissedStart.tellTags(client, gates);
		if (needsAll || !read(client, manager, listeners, then)) {
			client.schedule(() -> client.reloadResourcePacks().thenRunAsync(then, client)); // the new mods are on by then and can take part
			return;
		}
		if (files.stream().anyMatch(file -> file.contains("/lang/"))) client.getLanguageManager().onResourceManagerReload(manager);
	}

	/** @return false if one of them needs what the game itself prepares while it loads */
	private static boolean read(Minecraft client, ReloadableResourceManager manager, List<PreparableReloadListener> listeners, Runnable then) {
		if (listeners.isEmpty()) return true;
		try {
			SimpleReloadInstance.of(manager, listeners, Util.backgroundExecutor(), client, CompletableFuture.completedFuture(Unit.INSTANCE)).done().thenRunAsync(then, client).exceptionally(problem -> {
				LOG.error("New mods could not read their files", problem);
				return null;
			});
			return true;
		} catch (RuntimeException missing) {
			LOG.info("New mods cannot read their files alone, everything loads again", missing);
			return false;
		}
	}

	/** @return like {@code some_mod/lang/en_us.json} */
	private static List<String> assets(ModContainer mod) {
		List<String> files = new ArrayList<>();
		for (Path root : mod.getRootPaths()) {
			Path assets = root.resolve("assets");
			if (!Files.isDirectory(assets)) continue;
			try (Stream<Path> found = Files.find(assets, Integer.MAX_VALUE, (path, about) -> about.isRegularFile())) {
				found.forEach(path -> files.add(assets.relativize(path).toString().replace('\\', '/')));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return files;
	}

	/** Files for the game itself or for another mod count too, because those have read theirs already. */
	private static boolean needsLoading(String file, Set<String> mods) {
		int slash = file.indexOf('/');
		if (slash < 0) return false;
		String owner = file.substring(0, slash);
		String path = file.substring(slash + 1);
		if (path.startsWith("lang/")) return false;
		return FabricLoader.getInstance().isModLoaded(owner) && !mods.contains(owner) || ONLY_WHILE_LOADING.matcher(path).matches();
	}

	/** Behind the other mods and before the packs of the player. The packs that are open stay open. */
	private static void addPacks(ReloadableResourceManager manager, Set<String> mods) {
		//? if >=1.21.4 {
		List<ModPackResources> all = ModPackResourcesUtil.getModResourcePacks(FabricLoader.getInstance(), PackType.CLIENT_RESOURCES, null);
		//?} else {
		/*List<ModPackResources> all = new ArrayList<>();
		ModPackResourcesUtil.appendModResourcePacks(all, PackType.CLIENT_RESOURCES, null);
		*///?}
		List<ModPackResources> added = all.stream()
				.filter(pack -> mods.contains(pack.getFabricModMetadata().getId())).toList();
		if (added.isEmpty()) return;
		List<PackResources> packs = new ArrayList<>(manager.listPacks().toList());
		int place = Math.min(1, packs.size());
		for (int i = 0; i < packs.size(); i++) {
			if (packs.get(i) instanceof ModPackResources) place = i + 1;
		}
		packs.addAll(place, added);
		((ResourceManagerAccess) manager).livemods$use(new MultiPackResourceManager(PackType.CLIENT_RESOURCES, packs));
	}
}
