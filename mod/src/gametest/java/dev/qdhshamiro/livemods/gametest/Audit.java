package dev.qdhshamiro.livemods.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

import org.spongepowered.asm.mixin.MixinEnvironment;

import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/**
 * With {@code -Dlivemods.audit=<file>} the game only loads every class that some mod changes, lets Java verify them, writes
 * down which hooks have no switch, and ends before it opens a window.
 */
public final class Audit implements PreLaunchEntrypoint {
	private record Mod(int hooks, List<String> open, List<String> broken) {
	}

	@Override
	public void onPreLaunch() {
		String file = System.getProperty("livemods.audit");
		if (file == null) return;
		int exit = 0;
		try {
			MixinEnvironment.getCurrentEnvironment().audit();
			Map<String, Mod> mods = new TreeMap<>();
			FabricLoader.getInstance().getAllMods().forEach(mod -> {
				String id = mod.getMetadata().getId();
				List<Hook> hooks = HookRegistry.of(id);
				if (hooks.isEmpty()) return;
				List<String> broken = hooks.stream().map(Hook::target).distinct().map(Audit::verify).filter(Objects::nonNull).toList();
				mods.put(id, new Mod(hooks.size(), HookRegistry.open(id).stream().map(Hook::toString).toList(), broken));
			});
			Files.writeString(Path.of(file), new GsonBuilder().setPrettyPrinting().create().toJson(mods));
		} catch (IOException | RuntimeException | LinkageError e) {
			e.printStackTrace();
			exit = 1;
		}
		System.out.flush();
		Runtime.getRuntime().halt(exit);
	}

	/** Java looks at the code of a class when it links it. Asking for the fields does that and runs nothing of the class. */
	private static String verify(String name) {
		try {
			Class.forName(name, false, Audit.class.getClassLoader()).getDeclaredFields();
			return null;
		} catch (ClassNotFoundException | LinkageError e) {
			return name + ": " + e;
		}
	}
}
