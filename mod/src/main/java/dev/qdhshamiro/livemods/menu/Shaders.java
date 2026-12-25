package dev.qdhshamiro.livemods.menu;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.mojang.logging.LogUtils;

import net.fabricmc.loader.api.FabricLoader;

import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.menu.Game.Pack;
import dev.qdhshamiro.livemods.engine.source.Kind;

/** Does what the menu of Iris does. LiveMods works without Iris, so all calls go the long way. */
final class Shaders {
	private static final Logger LOG = LogUtils.getLogger();
	private static final String IRIS = "iris";
	private static final String MAIN = "net.irisshaders.iris.Iris";
	private static final String API = "net.irisshaders.iris.api.v0.IrisApi";
	private static final String API_CONFIG = "net.irisshaders.iris.api.v0.IrisApiConfig";

	private FileTime seen;
	private List<Path> packs = List.of();

	/** Whether shaders can run right now. */
	boolean isThere() {
		return FabricLoader.getInstance().isModLoaded(IRIS) && Gates.isOn(IRIS);
	}

	List<Pack> all() {
		if (!isThere()) return List.of();
		try {
			String active = active();
			return files().stream().map(file -> {
				String name = file.getFileName().toString();
				return new Pack(Kind.SHADER, name, name.endsWith(".zip") ? name.substring(0, name.length() - 4) : name, "", name.equals(active), file);
			}).toList();
		} catch (ReflectiveOperationException | IOException e) {
			LOG.warn("Iris is not what it was", e);
			return List.of();
		}
	}

	void turn(String name, boolean on) {
		if (!isThere()) return;
		try {
			if (on) {
				Object config = call(MAIN, "getIrisConfig");
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, name);
				// options the player has picked, but not applied, belong to the shader from before
				call(MAIN, "clearShaderPackOptionQueue");
			}
			// saves and loads
			Class.forName(API_CONFIG).getMethod("setShadersEnabledAndApply", boolean.class).invoke(config(), on);
		} catch (ReflectiveOperationException e) {
			LOG.warn("{} stays as it is", name, e);
		}
	}

	/** @return null if there is none */
	private static String active() throws ReflectiveOperationException {
		if (!(boolean) Class.forName(API_CONFIG).getMethod("areShadersEnabled").invoke(config())) return null;
		Object config = call(MAIN, "getIrisConfig");
		return (String) ((Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config)).orElse(null);
	}

	/** Iris opens every file for this, so only after something came or went. */
	private List<Path> files() throws ReflectiveOperationException, IOException {
		Path folder = ((Path) call(MAIN, "getShaderpacksDirectory")).toAbsolutePath().normalize();
		FileTime now = ResourcePacks.changed(folder);
		if (now.equals(seen)) return packs;
		if (Files.isDirectory(folder)) {
			try (Stream<Path> files = Files.list(folder)) {
				packs = files.filter(Shaders::isShader).sorted().toList();
			}
		}
		seen = now;
		return packs;
	}

	private static boolean isShader(Path file) {
		try {
			return (boolean) Class.forName(MAIN).getMethod("isValidShaderpack", Path.class).invoke(null, file);
		} catch (InvocationTargetException e) {
			LOG.warn("{} cannot be read: {}", file, e.getCause().toString());
			return false;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object config() throws ReflectiveOperationException {
		return Class.forName(API).getMethod("getConfig").invoke(call(API, "getInstance"));
	}

	private static Object call(String type, String method) throws ReflectiveOperationException {
		return Class.forName(type).getMethod(method).invoke(null);
	}
}
