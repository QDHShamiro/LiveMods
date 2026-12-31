package dev.qdhshamiro.livemods.part;

//? if >=1.21.2 {
import java.lang.reflect.Field;
//? if >=26.1
//import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
//? if >=26.1
//import java.util.function.BiConsumer;
//? if <26.3
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
//? if >=26.1
//import net.minecraft.resources.RegistryValidator;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.tags.TagNetworkSerialization;
//? if >=26.1
//import net.minecraft.util.Util;
//? if >=26.1
//import com.mojang.serialization.Codec;

import net.fabricmc.fabric.impl.registry.sync.DynamicRegistriesImpl;

import dev.qdhshamiro.livemods.mixin.RegistryAccessAccess;

/**
 * Some lists come from data packs, like biomes, enchantments and kinds of damage. The game reads them when a world opens and never again.
 * For new mods it reads them once more, but only what is new, and goes on with the lists the world already has.
 */
public final class WorldRegistries {
	/** Lists the game shall go on with. Empty unless new mods join, it makes new ones then. */
	private static volatile Map<ResourceKey<?>, MappedRegistry<?>> open = Map.of();

	/** For lists of data packs. */
	public interface Reopened {
		/** More can come in until the game closes the list. */
		void livemods$reopen();

		boolean livemods$isOpenAgain();

		/** Closes it if the game has not, and drops what was only named. */
		void livemods$finish();
	}

	private WorldRegistries() {
	}

	/** @param fresh what the game wants to fill */
	@SuppressWarnings("unchecked")
	public static <T> MappedRegistry<T> goOn(MappedRegistry<T> fresh) {
		MappedRegistry<?> known = open.get(fresh.key());
		return known == null ? fresh : (MappedRegistry<T>) known;
	}

	/** @return whether a mod has brought a list of its own that this world does not have */
	public static boolean lacksOne(MinecraftServer world) {
		return all().stream().anyMatch(each -> !has(world.registryAccess(), each.key()));
	}

	/** The world has to stand still. */
	static void join(Minecraft client, IntegratedServer world) {
		try (MultiPackResourceManager files = files(world)) {
			readTags(world, files);
			read(world, files);
		}
		ClientPacketListener connection = client.getConnection();
		if (connection != null) send(world, connection.registryAccess());
	}

	private static List<RegistryDataLoader.RegistryData<?>> all() {
		//? if >=26.1
		//return DynamicRegistriesImpl.getWorldRegistries();
		//? else
		return DynamicRegistriesImpl.getDynamicRegistries();
	}

	/** Some mods add a list straight to those of the game. Fabric API has copied them before that, and worlds open with its copy. */
	@SuppressWarnings("unchecked")
	static void takeOver() {
		//? if >=26.3
		//List<RegistryDataLoader.RegistryData<?>> game = RegistryDataLoader.WORLD_REGISTRIES;
		//? else
		List<RegistryDataLoader.RegistryData<?>> game = RegistryDataLoader.WORLDGEN_REGISTRIES;
		Set<ResourceKey<?>> known = new HashSet<>();
		all().forEach(each -> known.add(each.key()));
		//? if >=26.1
		//List<RegistryDataLoader.RegistryData<?>> added = Stream.concat(game.stream(), ofWunderLib().stream()).filter(each -> known.add(each.key())).toList();
		//? else
		List<RegistryDataLoader.RegistryData<?>> added = game.stream().filter(each -> !known.contains(each.key())).toList();
		if (added.isEmpty()) return;
		for (Object field : Insides.fields(DynamicRegistriesImpl.class, null)) {
			if (field instanceof List<?> list && list.contains(game.get(0))) ((List<Object>) list).addAll(added);
		}
	}

	//? if >=26.1 {
	/*// WunderLib keeps the lists of its mods for itself and gives them to the game only once.
	private static List<RegistryDataLoader.RegistryData<?>> ofWunderLib() {
		List<RegistryDataLoader.RegistryData<?>> lists = new ArrayList<>();
		BiConsumer<ResourceKey<? extends Registry<Object>>, Codec<Object>> take = (key, codec) -> {
			if (codec != null) lists.add(new RegistryDataLoader.RegistryData<>(key, codec, RegistryValidator.none()));
		};
		try {
			Class<?> lib = Class.forName("de.ambertation.wunderlib.core.impl.registry.DatapackRegistryBuilderImpl");
			lib.getMethod("forEach", BiConsumer.class).invoke(null, take);
			// it would say about the lists of the next mod that they come too late
			Field told = lib.getDeclaredField("didCaptureRegistryList");
			told.setAccessible(true);
			told.setBoolean(null, false);
		} catch (ClassNotFoundException | NoSuchMethodException notThere) {
			return List.of();
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("WunderLib does not tell its lists", e);
		}
		return lists;
	}
	*///?}

	private static boolean has(RegistryAccess lists, ResourceKey<?> key) {
		return lists.registries().anyMatch(each -> each.key().equals(key));
	}

	/** With the packs of the new mods, like the command for it finds them. */
	private static MultiPackResourceManager files(IntegratedServer world) {
		PackRepository packs = world.getPackRepository();
		Set<String> before = new HashSet<>(packs.getAvailableIds());
		packs.reload();
		Set<String> selected = new LinkedHashSet<>(packs.getSelectedIds());
		List<String> disabled = world.getWorldData().getDataConfiguration().dataPacks().getDisabled();
		for (String pack : packs.getAvailableIds()) {
			if (!before.contains(pack) && !disabled.contains(pack)) selected.add(pack);
		}
		packs.setSelected(selected);
		return new MultiPackResourceManager(PackType.SERVER_DATA, packs.openAllSelected());
	}

	/** Entries of the lists name tags of blocks, items and the like, and new items do so too. */
	private static void readTags(IntegratedServer world, ResourceManager files) {
		TagLoader.loadTagsForExistingRegistries(files, world.registries().getLayer(RegistryLayer.STATIC)).forEach(each -> each.apply());
	}

	private static void read(IntegratedServer world, ResourceManager files) {
		//? if >=26.3
		//RegistryAccess.Frozen lists = world.registries().getLayer(RegistryLayer.WORLD);
		//? else
		RegistryAccess.Frozen lists = world.registries().getLayer(RegistryLayer.WORLDGEN);
		Set<Identifier> known = new HashSet<>();
		lists.registries().forEach(each -> {
			//? if >=1.21.4
			FileToIdConverter names = FileToIdConverter.registry(each.key());
			//? else
			//FileToIdConverter names = FileToIdConverter.json(net.minecraft.core.registries.Registries.elementsDirPath(each.key()));
			each.value().keySet().forEach(name -> known.add(names.idToFile(name)));
		});
		ResourceManager missing = new Missing(files, known);
		//? if >=26.1
		//RegistryAccess all = reopen(lists, () -> RegistryDataLoader.load(missing, builtIn(world), all(), Util.backgroundExecutor()).join());
		//? else
		RegistryAccess all = reopen(lists, () -> RegistryDataLoader.load(missing, builtIn(world), all()));
		addNew(all, lists, world.registryAccess());
	}

	/** The player has a copy, and it has to stay in the same order. */
	private static void send(IntegratedServer world, RegistryAccess lists) {
		Map<ResourceKey<?>, Set<Identifier>> known = new HashMap<>();
		lists.registries().forEach(each -> known.put(each.key(), each.value().keySet()));
		Map<ResourceKey<? extends Registry<?>>, TagNetworkSerialization.NetworkPayload> tags = TagNetworkSerialization.serializeTagsToNetwork(world.registries());
		Map<ResourceKey<? extends Registry<?>>, RegistryDataLoader.NetworkedRegistryData> news = new HashMap<>();
		RegistrySynchronization.packRegistries(world.registryAccess().createSerializationContext(NbtOps.INSTANCE), world.registryAccess(), Set.of(), (key, entries) -> {
			Set<Identifier> has = known.getOrDefault(key, Set.of());
			List<RegistrySynchronization.PackedRegistryEntry> added = entries.stream().filter(each -> !has.contains(each.id())).toList();
			news.put(key, new RegistryDataLoader.NetworkedRegistryData(added, tags.getOrDefault(key, TagNetworkSerialization.NetworkPayload.EMPTY)));
		});
		List<RegistryDataLoader.RegistryData<?>> wanted = RegistryDataLoader.SYNCHRONIZED_REGISTRIES;
		//? if >=26.1
		//RegistryAccess all = reopen(lists, () -> RegistryDataLoader.load(news, file -> Optional.empty(), builtIn(world), wanted, Util.backgroundExecutor()).join());
		//? else
		RegistryAccess all = reopen(lists, () -> RegistryDataLoader.load(news, file -> Optional.empty(), builtIn(world), wanted));
		addNew(all, lists);
	}

	/** The world and the player share these. */
	private static List<HolderLookup.RegistryLookup<?>> builtIn(IntegratedServer world) {
		return TagLoader.buildUpdatedLookups(world.registries().getLayer(RegistryLayer.STATIC), List.of());
	}

	/** @param reading goes on with these lists as long as it runs */
	private static RegistryAccess reopen(RegistryAccess lists, Supplier<RegistryAccess.Frozen> reading) {
		Set<ResourceKey<?>> fromPacks = new HashSet<>();
		all().forEach(each -> fromPacks.add(each.key()));
		Map<ResourceKey<?>, MappedRegistry<?>> reopened = new LinkedHashMap<>();
		lists.registries().forEach(each -> {
			if (fromPacks.contains(each.key()) && each.value() instanceof MappedRegistry<?> list) reopened.put(each.key(), list);
		});
		reopened.values().forEach(each -> ((Reopened) each).livemods$reopen());
		open = reopened;
		Object told = tellWorldWeaver(null);
		try {
			return reading.get();
		} finally {
			open = Map.of();
			if (told != null) tellWorldWeaver(told);
			reopened.values().forEach(each -> ((Reopened) each).livemods$finish());
		}
	}

	/**
	 * WorldWeaver takes a world that is there for a sign that its biomes are ready, and these only come at the end of the reading.
	 *
	 * @param lists what it shall think the world has, null as long as there is no world
	 * @return what it has thought before
	 */
	private static Object tellWorldWeaver(Object lists) {
		try {
			Class<?> state = Class.forName("org.betterx.wover.state.impl.WorldStateImpl");
			Object all = state.getField("INSTANCE").get(null);
			Field field = state.getField("currentAllStageRegistryAccess");
			Object before = field.get(all);
			field.set(all, lists);
			return before;
		} catch (ReflectiveOperationException notThere) {
			return null; // or another version, which does not ask
		}
	}

	/** Some lists only exist since the new mods came. */
	private static void addNew(RegistryAccess from, RegistryAccess... to) {
		for (RegistryAccess each : to) {
			Map<ResourceKey<? extends Registry<?>>, Registry<?>> lists = new HashMap<>();
			from.registries().forEach(list -> lists.put(list.key(), list.value()));
			each.registries().forEach(list -> lists.put(list.key(), list.value()));
			((RegistryAccessAccess) each).livemods$use(Map.copyOf(lists));
		}
	}

	/** Leaves out the entries that were read when the world opened. */
	private record Missing(ResourceManager files, Set<Identifier> known) implements ResourceManager {
		@Override
		//? if >=26.3 {
		/*public Map<Identifier, Resource> listResources(String folder, Selector filter) {
			return files.listResources(folder, file -> filter.isIncluded(file) && !known.contains(file));
		}
		*///?} else {
		public Map<Identifier, Resource> listResources(String folder, Predicate<Identifier> filter) {
			return files.listResources(folder, filter.and(file -> !known.contains(file)));
		}
		//?}

		@Override
		//? if >=26.3
		//public Map<Identifier, List<Resource>> listResourceStacks(String folder, Selector filter) {
		//? else
		public Map<Identifier, List<Resource>> listResourceStacks(String folder, Predicate<Identifier> filter) {
			return files.listResourceStacks(folder, filter);
		}

		@Override
		public Optional<Resource> getResource(Identifier file) {
			return files.getResource(file);
		}

		@Override
		public List<Resource> getResourceStack(Identifier file) {
			return files.getResourceStack(file);
		}

		@Override
		public Set<String> getNamespaces() {
			return files.getNamespaces();
		}

		@Override
		public Stream<PackResources> listPacks() {
			return files.listPacks();
		}
	}
}
//?}
