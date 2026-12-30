package mod.d;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Many mods decide with such a class which of their mixins are used. Mixin loads it while it reads the file. */
public final class Plugin implements IMixinConfigPlugin {
	private static final Choice CHOICE = new Choice();
	private static final Set<String> STARTED = new HashSet<>();
	/** Such a class can bring others of the mod into the game before it has changed anything there. */
	private static final Class<?> EARLY = ModD.class;

	/** One more class to load. */
	private static final class Choice {
		boolean takes(String mixin) {
			return !mixin.endsWith("NeverMixin");
		}
	}

	/** Those of some mods only do that once in a game. */
	@Override
	public void onLoad(String mixinPackage) {
		if (!STARTED.add(mixinPackage) || EARLY.isInterface()) throw new IllegalStateException(mixinPackage + " starts twice");
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		return CHOICE.takes(mixin);
	}

	@Override
	public void acceptTargets(Set<String> mine, Set<String> others) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
	}

	@Override
	public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
	}
}
