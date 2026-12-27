package dev.qdhshamiro.livemods.engine.load;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.qdhshamiro.livemods.engine.boost.MixinFile;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.impl.ModContainerImpl;

/**
 * Mods that may join, checked against the ones that run.
 *
 * @param jars   the files the player chose
 * @param mods   what is in them and does not run yet, also from jars inside
 * @param mixins of all of them
 * @param loaded the mods that ran during the check
 * @param gone   old copies of some of them, which the new ones replace
 * @param beside older copies of some of them, which stay for those who use them
 * @param renamed ids whose classes have other names than in their files
 * @param moved  classes under new names, for whoever joins later
 */
public record NewMods(List<Path> jars, List<ModContainerImpl> mods, List<MixinFile> mixins, List<ModContainer> loaded, List<ModContainerImpl> gone,
		List<ModContainerImpl> beside, Set<String> renamed, Map<String, String> moved) {
	public Set<String> ids() {
		Set<String> ids = new LinkedHashSet<>();
		mods.forEach(mod -> ids.add(mod.getMetadata().getId()));
		return ids;
	}

	/** The mod in the first file. */
	public String first() {
		return mods.stream().filter(mod -> mod.getOrigin().getKind() == ModOrigin.Kind.PATH && mod.getOrigin().getPaths().contains(jars.get(0).toAbsolutePath().normalize()))
				.findFirst().orElseThrow().getMetadata().getId();
	}
}
