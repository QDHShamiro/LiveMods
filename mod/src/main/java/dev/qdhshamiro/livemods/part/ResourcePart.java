package dev.qdhshamiro.livemods.part;

import java.io.IOException;
import java.io.UncheckedIOException;
//? if <1.21.9
//import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.mojang.logging.LogUtils;

//? if <1.21.9
//import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.v1.pack.ModPackResources;
//? if >=1.21.9 {
import net.fabricmc.fabric.impl.resource.ResourceLoaderImpl;
//?} else {
/*import net.fabricmc.fabric.impl.resource.loader.ResourceManagerHelperImpl;
*///?}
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
	private static CompletableFuture<Void> next;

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
		List<PreparableReloadListener> listeners = takeAdded(gates);
		List<String> files = mods.stream().flatMap(mod -> FabricLoader.getInstance().getModContainer(mod).stream()).flatMap(mod -> assets(mod).stream()).toList();
		Minecraft client = Minecraft.getInstance();
		ReloadableResourceManager manager = (ReloadableResourceManager) client.getResourceManager();
		addPacks(manager, mods);
		NewShaders.read(client, manager, files);
		boolean needsAll = LateObjects.isWaiting(PackRepository.class, gates) || files.stream().anyMatch(file -> needsLoading(file, mods));
		Runnable then = () -> MissedStart.tellTags(client, gates);
		if (needsAll || !read(client, manager, listeners, then)) {
			load(client).thenRunAsync(then, client); // the new mods are on by then and can take part
			return;
		}
		if (files.stream().anyMatch(file -> file.contains("/lang/"))) client.getLanguageManager().onResourceManagerReload(manager);
	}

	/** Everything loads again in a moment. Who asks for it until then gets the same one. */
	static CompletableFuture<Void> load(Minecraft client) {
		if (next != null) return next;
		CompletableFuture<Void> loaded = new CompletableFuture<>();
		next = loaded;
		client.schedule(() -> {
			next = null;
			client.reloadResourcePacks().whenComplete((nothing, problem) -> {
				if (problem == null) loaded.complete(null);
				else loaded.completeExceptionally(problem);
			});
		});
		return loaded;
	}

	/** New mods can still add something that reads files after they have joined. */
	static void readNew(BitSet gates) {
		Minecraft client = Minecraft.getInstance();
		if (!read(client, (ReloadableResourceManager) client.getResourceManager(), takeAdded(gates), () -> { })) load(client);
	}

	private static List<PreparableReloadListener> takeAdded(BitSet gates) {
		List<PreparableReloadListener> listeners = ADDED.stream().filter(added -> added.isWanted(gates)).map(Added::listener).toList();
		ADDED.clear();
		return listeners;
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

	/** Fabric takes no second listener with the same name, and keeps the packs a mod has brought along. */
	@Override
	public void retired(BitSet gates) throws ReflectiveOperationException {
		Set<String> mods = gates.stream().mapToObj(Gates::nameOf).map(gone -> gone.substring(0, gone.lastIndexOf('#'))).collect(Collectors.toSet());
		for (PackType type : PackType.values()) {
			//? if >=1.21.9 {
			forget(ResourceLoaderImpl.get(type), gates);
			//?} else {
			/*forget(ResourceManagerHelperImpl.get(type), gates);
			*///?}
		}
		//? if >=1.21.9 {
		forgetPacks(ResourceLoaderImpl.class, mods);
		//?} else {
		/*forgetPacks(ResourceManagerHelperImpl.class, mods);
		*///?}
	}

	/** Its lists by name lose the entry and with it the name, its sets of names lose the name. */
	private static void forget(Object loader, BitSet gates) throws ReflectiveOperationException {
		List<Object> fields = Insides.fields(loader.getClass(), loader);
		Set<Object> names = new HashSet<>();
		for (Object field : fields) {
			if (field instanceof Map<?, ?> map) {
				map.entrySet().removeIf(entry -> isFrom(entry.getValue(), gates) && names.add(entry.getKey()));
			} else if (field instanceof Set<?> set) {
				for (Object each : set) {
					if (isFrom(each, gates)) names.add(nameOf(each));
				}
			}
		}
		for (Object field : fields) {
			if (field instanceof Set<?> set) set.removeIf(each -> names.contains(each) || isFrom(each, gates));
		}
	}

	/** Also if it only carries something of the mod, as a wrapper of Fabric does. */
	private static boolean isFrom(Object thing, BitSet gates) {
		return ModOwners.isFrom(thing, gates) || Insides.fields(thing.getClass(), thing).stream().anyMatch(part -> ModOwners.isFrom(part, gates));
	}

	private static Object nameOf(Object listener) throws ReflectiveOperationException {
		//? if <1.21.9 {
		/*if (listener instanceof IdentifiableResourceReloadListener named) return named.getFabricId();
		Method name = listener.getClass().getDeclaredMethod("id");
		name.setAccessible(true);
		return name.invoke(listener);
		*///?} else {
		return listener;
		//?}
	}

	private static void forgetPacks(Class<?> loader, Set<String> mods) {
		for (Object field : Insides.fields(loader, null)) {
			if (field instanceof Set<?> packs) {
				packs.removeIf(entry -> Insides.fields(entry.getClass(), entry).stream().anyMatch(part -> isOf(part, mods)));
			}
		}
	}

	/** @return whether this is the pack of one of these mods */
	private static boolean isOf(Object pack, Set<String> mods) {
		if (!(pack instanceof ModPackResources)) return false;
		return mods.contains(((ModPackResources) pack).getFabricModMetadata().getId());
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
		List<PackResources> packs = new ArrayList<>(manager.listPacks().toList());
		// the pack of a replaced copy would still show what the new one has dropped
		boolean wasThere = packs.removeIf(pack -> isOf(pack, mods));
		if (added.isEmpty() && !wasThere) return;
		int place = Math.min(1, packs.size());
		for (int i = 0; i < packs.size(); i++) {
			if (packs.get(i) instanceof ModPackResources) place = i + 1;
		}
		packs.addAll(place, added);
		((ResourceManagerAccess) manager).livemods$use(new MultiPackResourceManager(PackType.CLIENT_RESOURCES, packs));
	}
}
