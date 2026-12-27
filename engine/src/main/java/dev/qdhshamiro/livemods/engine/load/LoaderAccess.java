package dev.qdhshamiro.livemods.engine.load;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.entrypoint.EntrypointStorage;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.launch.FabricMixinBootstrap;
import net.fabricmc.loader.impl.metadata.EntrypointMetadata;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;

/** The steps Fabric Loader keeps to itself, because it only takes them at the start of the game. */
final class LoaderAccess {
	private static final FabricLoaderImpl LOADER = FabricLoaderImpl.INSTANCE;

	private LoaderAccess() {
	}

	private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
		Field field = owner.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static Object invoke(Class<?> owner, String name, Class<?>[] types, Object... values) throws ReflectiveOperationException {
		Method method = owner.getDeclaredMethod(name, types);
		method.setAccessible(true);
		return method.invoke(null, values);
	}

	/** A loaded mod in the form the loader resolves, as if it was a file of its own. */
	static ModCandidateImpl candidate(ModContainerImpl mod) throws ReflectiveOperationException {
		Class<?>[] types = {List.class, LoaderModMetadata.class, boolean.class, Collection.class};
		return (ModCandidateImpl) invoke(ModCandidateImpl.class, "createPlain", types, mod.getCodeSourcePaths(), mod.getMetadata(), false, List.of());
	}

	/** Its classes come from a copy, but everybody who asks should hear where the mod really is. */
	static void setOrigin(ModCandidateImpl mod, Path jar) throws ReflectiveOperationException {
		field(ModCandidateImpl.class, "originPaths").set(mod, List.of(jar));
	}

	/** The version of Mixin the mod was made for. */
	static int mixinVersion(ModContainerImpl mod) throws ReflectiveOperationException {
		Class<?> decorator = Class.forName(FabricMixinBootstrap.class.getName() + "$MixinConfigDecorator");
		return (int) invoke(decorator, "getMixinCompat", new Class<?>[] {ModContainerImpl.class}, mod);
	}

	@SuppressWarnings("unchecked")
	static Map<String, LanguageAdapter> adapters() throws ReflectiveOperationException {
		return (Map<String, LanguageAdapter>) field(FabricLoaderImpl.class, "adapterMap").get(LOADER);
	}

	/**
	 * From now on the loader knows these mods and no longer the old copies, also not their entrypoints. Other threads may
	 * be going through its lists, so it gets new ones. Those in {@code beside} leave the list too, but what they have
	 * started stays, so their entrypoints do.
	 *
	 * @return puts everything back
	 */
	static Runnable register(List<ModContainerImpl> added, List<ModContainerImpl> gone, List<ModContainerImpl> beside) throws ReflectiveOperationException {
		Field list = field(FabricLoaderImpl.class, "mods");
		@SuppressWarnings("unchecked")
		Map<String, ModContainerImpl> byId = (Map<String, ModContainerImpl>) field(FabricLoaderImpl.class, "modMap").get(LOADER);
		@SuppressWarnings("unchecked")
		List<ModContainerImpl> before = (List<ModContainerImpl>) list.get(LOADER);
		List<ModContainerImpl> after = new ArrayList<>(before);
		after.removeAll(gone);
		after.removeAll(beside);
		after.addAll(added);
		Runnable entries = removeEntrypoints(gone);
		list.set(LOADER, after);
		Map<String, ModContainerImpl> names = new HashMap<>(byId);
		byId.values().removeAll(gone);
		byId.values().removeAll(beside);
		for (ModContainerImpl mod : added) {
			byId.put(mod.getMetadata().getId(), mod);
			mod.getMetadata().getProvides().forEach(name -> byId.put(name, mod));
		}
		return () -> {
			byId.values().removeAll(added);
			byId.putAll(names);
			entries.run();
			try {
				list.set(LOADER, before);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e); // it was possible a moment ago
			}
		};
	}

	@SuppressWarnings("unchecked")
	private static Runnable removeEntrypoints(List<ModContainerImpl> gone) throws ReflectiveOperationException {
		Object storage = field(FabricLoaderImpl.class, "entrypointStorage").get(LOADER);
		Map<String, List<Object>> byKey = (Map<String, List<Object>>) field(EntrypointStorage.class, "entryMap").get(storage);
		Map<String, List<Object>> before = new HashMap<>();
		for (Map.Entry<String, List<Object>> each : byKey.entrySet()) {
			List<Object> kept = new ArrayList<>();
			for (Object entry : each.getValue()) {
				Method mod = entry.getClass().getDeclaredMethod("getModContainer");
				mod.setAccessible(true);
				if (!gone.contains(mod.invoke(entry))) kept.add(entry);
			}
			if (kept.size() == each.getValue().size()) continue;
			before.put(each.getKey(), each.getValue());
			each.setValue(kept);
		}
		return () -> byKey.putAll(before);
	}

	/** Creates the languages a mod brings along. */
	static void addAdapters(ModContainerImpl mod) throws ReflectiveOperationException {
		for (Map.Entry<String, String> adapter : mod.getMetadata().getLanguageAdapterDefinitions().entrySet()) {
			Class<?> type = Class.forName(adapter.getValue(), true, FabricLauncherBase.getLauncher().getTargetClassLoader());
			adapters().put(adapter.getKey(), (LanguageAdapter) type.getDeclaredConstructor().newInstance());
		}
	}

	/** Nothing of the mod runs yet. */
	static void addEntrypoints(ModContainerImpl mod) throws Exception {
		EntrypointStorage storage = (EntrypointStorage) field(FabricLoaderImpl.class, "entrypointStorage").get(LOADER);
		for (String key : mod.getMetadata().getEntrypointKeys()) {
			for (EntrypointMetadata entry : mod.getMetadata().getEntrypoints(key)) {
				if (!LiveLoader.ONLY_FOR_THE_START.contains(entry.getValue())) storage.add(mod, key, entry, adapters());
			}
		}
	}
}
