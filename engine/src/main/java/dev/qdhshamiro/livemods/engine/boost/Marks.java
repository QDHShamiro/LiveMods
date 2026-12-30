package dev.qdhshamiro.livemods.engine.boost;

import java.util.List;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.util.Annotations;

/**
 * The annotations of a hook. As soon as MixinExtras has used a mixin once, those of a hook with extra parameters are in a
 * wrapper, for good. When mods need a second try to join, the hook has to look the same as in the first one.
 */
final class Marks {
	private static final String WRAPPER = "/mixinextras/sugar/impl/SugarWrapper;";

	private Marks() {
	}

	/** @param end of the desc of the annotation */
	static AnnotationNode of(MethodNode hook, String end) {
		if (hook.visibleAnnotations == null) return null;
		for (AnnotationNode each : hook.visibleAnnotations) {
			AnnotationNode mark = each.desc.endsWith(WRAPPER) ? Annotations.getValue(each, "original") : each;
			if (mark != null && mark.desc.endsWith(end)) return mark;
		}
		return null;
	}

	/** @return what is written at one of the parameters */
	static List<AnnotationNode> ofParameter(MethodNode hook, int index) {
		if (hook.visibleAnnotations != null) {
			for (AnnotationNode each : hook.visibleAnnotations) {
				if (!each.desc.endsWith(WRAPPER)) continue;
				List<AnnotationNode> all = Annotations.getValue(each, "sugars", true);
				return index < all.size() ? List.of(all.get(index)) : List.of();
			}
		}
		List<AnnotationNode>[] all = hook.invisibleParameterAnnotations;
		return all == null || index >= all.length || all[index] == null ? List.of() : all[index];
	}
}
