package mini.harness;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.game.patch.GameTransformer;
import net.fabricmc.loader.impl.launch.FabricLauncher;
import net.fabricmc.loader.impl.metadata.BuiltinModMetadata;
import net.fabricmc.loader.impl.util.Arguments;

/** Starts the real Fabric Loader with a game of a few classes. */
public final class MiniGameProvider implements GameProvider {
	private final List<Path> game = paths(System.getProperty("mini.gamePath"));

	public MiniGameProvider() throws IOException {
		Files.createDirectories(getLaunchDirectory());
	}

	private static List<Path> paths(String joined) {
		return Stream.of(joined.split(File.pathSeparator)).map(Path::of).filter(Files::exists).toList();
	}

	@Override
	public String getGameId() {
		return "minigame";
	}

	@Override
	public String getGameName() {
		return "Mini Game";
	}

	@Override
	public String getRawGameVersion() {
		return "1.0.0";
	}

	@Override
	public String getNormalizedGameVersion() {
		return "1.0.0";
	}

	@Override
	public Collection<BuiltinMod> getBuiltinMods() {
		return List.of(new BuiltinMod(game, new BuiltinModMetadata.Builder("minigame", "1.0.0").setName("Mini Game").build()));
	}

	@Override
	public String getEntrypoint() {
		return "mini.game.Game";
	}

	@Override
	public Path getLaunchDirectory() {
		return Path.of(System.getProperty("mini.gameDir"));
	}

	@Override
	public boolean requiresUrlClassLoader() {
		return false;
	}

	@Override
	public Set<BuiltinTransform> getBuiltinTransforms(String className) {
		return Set.of(BuiltinTransform.CLASS_TWEAKS);
	}

	@Override
	public boolean isEnabled() {
		return true;
	}

	@Override
	public boolean locateGame(FabricLauncher launcher, String[] args) {
		return true;
	}

	@Override
	public void initialize(FabricLauncher launcher) {
		List<Path> outside = new ArrayList<>(launcher.getClassPath());
		outside.removeAll(game);
		for (String group : System.getProperty("fabric.classPathGroups").split(File.pathSeparator + "+")) outside.remove(Path.of(group));
		launcher.setValidParentClassPath(outside);
	}

	@Override
	public GameTransformer getEntrypointTransformer() {
		return new GameTransformer() {
			@Override
			public byte[] transform(String className) {
				return null;
			}
		};
	}

	@Override
	public void unlockClassPath(FabricLauncher launcher) {
		game.forEach(launcher::addToClassPath);
	}

	@Override
	public void launch(ClassLoader loader) {
	}

	@Override
	public Arguments getArguments() {
		return new Arguments();
	}

	@Override
	public String[] getLaunchArguments(boolean sanitize) {
		return new String[0];
	}
}
