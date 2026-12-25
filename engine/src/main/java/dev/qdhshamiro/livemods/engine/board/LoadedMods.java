package dev.qdhshamiro.livemods.engine.board;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModOrigin;

import dev.qdhshamiro.livemods.engine.boot.AlwaysOn;

/** Reads the {@link ModGraph} from the loader. */
final class LoadedMods {
	private static final String INNER_JARS = "META-INF/jars";
	private static final Pattern VERSION = Pattern.compile("[-_+]v?\\d+\\..*$|\\.jar$");

	private LoadedMods() {
	}

	static ModGraph graph() {
		Collection<ModContainer> mods = FabricLoader.getInstance().getAllMods();
		Map<String, Integer> copies = new HashMap<>();
		for (ModContainer mod : mods) innerJars(mod).forEach(jar -> copies.merge(jar, 1, Integer::sum));
		List<ModNode> nodes = new ArrayList<>();
		for (ModContainer mod : mods) nodes.add(node(mod, copies));
		return new ModGraph(nodes);
	}

	private static ModNode node(ModContainer mod, Map<String, Integer> copies) {
		String id = mod.getMetadata().getId();
		Set<String> names = new HashSet<>(mod.getMetadata().getProvides());
		names.add(id);
		Set<String> needs = mod.getMetadata().getDependencies().stream()
				.filter(dependency -> dependency.getKind() == ModDependency.Kind.DEPENDS)
				.map(ModDependency::getModId)
				.collect(Collectors.toSet());
		String parent = mod.getContainingMod().map(outer -> outer.getMetadata().getId()).orElse(null);
		boolean shared = parent != null && copies.getOrDefault(jarName(mod.getOrigin()), 0) > 1;
		return new ModNode(id, names, needs, parent, shared, AlwaysOn.MODS.test(id));
	}

	/** The loader keeps one copy of a library and forgets who else brought it, so the jars have to be asked. */
	private static Set<String> innerJars(ModContainer mod) {
		Optional<Path> folder = mod.findPath(INNER_JARS);
		if (folder.isEmpty()) return Set.of();
		try (Stream<Path> jars = Files.list(folder.get())) {
			return jars.map(jar -> withoutVersion(jar.getFileName().toString())).collect(Collectors.toSet());
		} catch (IOException e) {
			return Set.of();
		}
	}

	private static String jarName(ModOrigin origin) {
		if (origin.getKind() != ModOrigin.Kind.NESTED) return "";
		String path = origin.getParentSubLocation();
		return withoutVersion(path.substring(path.lastIndexOf('/') + 1));
	}

	static String withoutVersion(String jar) {
		return VERSION.matcher(jar).replaceFirst("");
	}
}
