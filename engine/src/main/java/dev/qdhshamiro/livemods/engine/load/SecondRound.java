package dev.qdhshamiro.livemods.engine.load;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/**
 * SuperMartijn642's Core Lib collects what its mods bring, gives all of it to the game once and takes nothing more after
 * that. For mods that come later it does the same again, but only with what is theirs.
 */
final class SecondRound {
	private static final String LIBRARY = "supermartijn642corelib";
	private static final String PACKAGE = "com.supermartijn642.core.";
	private static final String MODS = "REGISTRATION_HELPER_MAP";

	private final Class<?> handler;
	private final List<String> closed;
	private final String register;
	private final Map<Object, Object> others = new HashMap<>();
	private final Map<Field, Boolean> before = new HashMap<>();

	private SecondRound(String handler, List<String> closed, String register) throws ReflectiveOperationException {
		this.handler = find("registry." + handler);
		this.closed = closed;
		this.register = register;
	}

	/** @return null if the library is not among those that have started already, or no new mod uses it */
	static SecondRound of(String key, List<ModContainerImpl> mods, Set<String> ids) throws ReflectiveOperationException {
		if (ids.contains(LIBRARY) || !FabricLoader.getInstance().isModLoaded(LIBRARY) || mods.stream().noneMatch(SecondRound::usesIt)) return null;
		return switch (key) {
			case "main" -> new SecondRound("RegistrationHandler", List.of("hasBeenRegistered"), "registerInternal");
			case "client" -> new SecondRound("ClientRegistrationHandler", List.of("haveRenderersBeenRegistered", "haveModelsBeenRegistered"), "registerRenderersInternal");
			default -> null;
		};
	}

	private static boolean usesIt(ModContainerImpl mod) {
		return mod.getMetadata().getDependencies().stream().anyMatch(each -> each.getKind() == ModDependency.Kind.DEPENDS && each.getModId().equals(LIBRARY));
	}

	/** Before the new mods start. */
	void open() throws ReflectiveOperationException {
		for (String name : closed) {
			Field field = field(name);
			before.put(field, field.getBoolean(null));
		}
		if (register.equals("registerInternal")) find("CoreLib").getMethod("beforeInitialize").invoke(null); // looks for fields that want to know what is registered
		others.putAll(mods());
		mods().clear();
		for (Field field : before.keySet()) field.setBoolean(null, false);
	}

	/** After that. */
	void close() throws ReflectiveOperationException {
		try {
			handler.getMethod(register).invoke(null);
		} finally {
			for (Map.Entry<Field, Boolean> each : before.entrySet()) each.getKey().setBoolean(null, each.getValue());
			others.forEach(mods()::putIfAbsent);
		}
	}

	@SuppressWarnings("unchecked")
	private Map<Object, Object> mods() throws ReflectiveOperationException {
		return (Map<Object, Object>) field(MODS).get(null);
	}

	private Field field(String name) throws ReflectiveOperationException {
		Field field = handler.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static Class<?> find(String name) throws ClassNotFoundException {
		return Class.forName(PACKAGE + name, true, FabricLauncherBase.getLauncher().getTargetClassLoader());
	}
}
