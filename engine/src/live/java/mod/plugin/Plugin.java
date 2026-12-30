package mod.plugin;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.transformers.TreeTransformer;

/** Gives Mixin another file while it is asked about its own, and looks into the loader like some do. */
public class Plugin implements IMixinConfigPlugin {
	// what stands in the loader for Mixin has to be what Mixin would put there, or this class cannot be loaded
	static {
		try {
			Object mixin = read(read(Plugin.class.getClassLoader(), "delegate"), "mixinTransformer");
			((TreeTransformer) mixin).getName();
			((IMixinTransformer) mixin).getExtensions();
			if (!MixinService.getService().getName().equals("Knot/Fabric")) throw new IllegalStateException("another service than at the start");
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object read(Object from, String name) throws ReflectiveOperationException {
		Field field = from.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(from);
	}

	@Override
	public List<String> getMixins() {
		Mixins.addConfiguration("mod-plugin-more.mixins.json");
		return null;
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
