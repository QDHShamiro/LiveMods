package dev.qdhshamiro.livemods.engine.load;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

/**
 * Mods for the library Yumi have entrypoints of their own. It calls them while the game fills its lists and once more when
 * the game is created, and it only knows the mods from that moment.
 */
final class YumiStart {
	static final String MAIN = "yumi:init";
	static final String CLIENT = "yumi:client_init";
	private static final String TYPES = "dev.yumi.mc.core.";

	private YumiStart() {
	}

	static boolean uses(ModContainer mod, String key) {
		return FabricLoader.getInstance().getEntrypointContainers(key, Object.class).stream().anyMatch(entry -> entry.getProvider() == mod);
	}

	/** @return whether the library comes together with these mods, so that it knows them all */
	static boolean isNew(Set<String> mods) throws ClassNotFoundException {
		int gate = ModOwners.of(type("impl.YumiFoundationMod"));
		return gate >= 0 && mods.contains(Gates.nameOf(gate));
	}

	/** The library calls {@link #MAIN} of all mods. What it does for {@link #CLIENT} is a hook that runs later. */
	static void startLibrary() throws Throwable {
		run(type("impl.YumiFoundationMod").getMethod("initialize"), null);
	}

	/** For a library that has started without this mod. */
	static void start(ModContainer mod, String key) throws Throwable {
		Class<?> type = key.equals(MAIN) ? type("api.entrypoint.ModInitializer") : type("api.entrypoint.client.ClientModInitializer");
		Method initialize = type.getMethod(key.equals(MAIN) ? "onInitialize" : "onInitializeClient", type("api.ModContainer"));
		Object known = tell(mod);
		for (EntrypointContainer<?> entry : FabricLoader.getInstance().getEntrypointContainers(key, type)) {
			if (entry.getProvider() == mod) run(initialize, entry.getEntrypoint(), known);
		}
	}

	/** @return what the library has for the mod */
	@SuppressWarnings("unchecked")
	private static Object tell(ModContainer mod) throws Throwable {
		Object library = type("impl.YumiModsImpl").getField("INSTANCE").get(null);
		Map<String, Object> names = (Map<String, Object>) field(library, "modsMap");
		String id = mod.getMetadata().getId();
		Object known = names.get(id);
		if (known != null) return known;
		var constructor = type("impl.mod.FabricModContainer").getDeclaredConstructor(ModContainer.class);
		constructor.setAccessible(true);
		known = constructor.newInstance(mod);
		names.put(id, known);
		((List<Object>) field(library, "mods")).add(known);
		return known;
	}

	private static Object field(Object owner, String name) throws ReflectiveOperationException {
		Field field = owner.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(owner);
	}

	private static Class<?> type(String name) throws ClassNotFoundException {
		return Class.forName(TYPES + name);
	}

	private static void run(Method method, Object target, Object... values) throws Throwable {
		try {
			method.invoke(target, values);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}
}
