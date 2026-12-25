package dev.qdhshamiro.livemods.engine.boot;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

/** Called before the first mixin of any mod is applied, which is when the switches have to be ready. */
public final class EnginePlugin implements IMixinConfigPlugin {
	private static final String GENERATED_INVOKERS = "net/fabricmc/fabric/impl/base/event/CombinedInvokerFactory.class";
	/** The method of a library in which a mixin of ours finds the calls to other mods. */
	private static final Map<String, String> CALLING = Map.of("BalmMapMixin", "fireEventHandler", "GlitchCoreEventMixin", "fire",
			"VoiceChatMixin", "dispatchEvent");

	@Override
	public void onLoad(String mixinPackage) {
		LiveEngine.install();
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return !mixinClassName.endsWith(".GeneratedInvokerMixin") || exists(GENERATED_INVOKERS);
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		String method = CALLING.get(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1));
		if (method != null && targetClass.methods.stream().noneMatch(one -> one.name.equals(method))) {
			MixinService.getService().getLogger("livemods").warn("{} looks different in this version, what mods hand to it stays on", targetClassName);
		}
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	private static boolean exists(String file) {
		return EnginePlugin.class.getClassLoader().getResource(file) != null;
	}
}
