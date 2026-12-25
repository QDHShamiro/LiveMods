package dev.qdhshamiro.livemods.engine.gate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.service.MixinService;

/**
 * Finds out what a merged method was in its mixin. Mixin renames handlers and takes the injector annotation off
 * while it applies them, so the untouched mixin class has to be asked.
 *
 * @param extras how many of the last parameters are extra ones of MixinExtras, for example {@code @Local}
 */
record HandlerOrigin(Kind kind, AnnotationNode annotation, int extras) {
	private static final Map<String, List<MethodNode>> SOURCES = new ConcurrentHashMap<>();

	/** @return null if the method is not an injector handler */
	static HandlerOrigin of(IMixinInfo mixin, MethodNode merged) {
		List<MethodNode> matches = new ArrayList<>();
		Set<String> names = originalNames(mixin, merged);
		for (MethodNode method : source(mixin)) {
			if (names.contains(method.name + method.desc)) matches.add(method);
		}
		if (matches.size() > 1) {
			List<MethodNode> exact = matches.stream().filter(method -> method.desc.equals(merged.desc)).toList();
			if (!exact.isEmpty()) matches = exact;
		}

		HandlerOrigin found = null;
		for (MethodNode method : matches) {
			HandlerOrigin origin = read(method);
			if (origin == null) continue;
			if (found != null && found.kind != origin.kind) return new HandlerOrigin(Kind.UNKNOWN, origin.annotation, origin.extras);
			found = origin;
		}
		return found;
	}

	@SuppressWarnings("unchecked")
	<T> T value(String name, T fallback) {
		List<Object> values = annotation.values;
		if (values == null) return fallback;
		for (int i = 0; i < values.size(); i += 2) {
			if (values.get(i).equals(name)) return (T) values.get(i + 1);
		}
		return fallback;
	}

	boolean targetsConstructor() {
		Object methods = value("method", null);
		return methods instanceof List<?> list && list.stream().anyMatch(method -> method.toString().contains("<init>") || method.toString().contains("<clinit>"));
	}

	private static Set<String> originalNames(IMixinInfo mixin, MethodNode merged) {
		Set<String> names = new HashSet<>();
		ClassInfo info = ClassInfo.forName(mixin.getClassName());
		if (info != null) {
			for (ClassInfo.Method method : info.getMethods()) {
				if (method.getName().equals(merged.name)) names.add(method.getOriginalName() + method.getOriginalDesc());
			}
		}
		if (names.isEmpty()) names.add(merged.name + merged.desc);
		return names;
	}

	private static List<MethodNode> source(IMixinInfo mixin) {
		return SOURCES.computeIfAbsent(mixin.getClassName(), name -> {
			ClassNode node;
			try {
				node = MixinService.getService().getBytecodeProvider().getClassNode(name, false);
			} catch (Exception generatedAtRuntime) {
				node = mixin.getClassNode(ClassReader.SKIP_FRAMES);
			}
			for (MethodNode method : node.methods) {
				method.instructions.clear();
				method.tryCatchBlocks.clear();
				method.localVariables = null;
			}
			return node.methods;
		});
	}

	private static HandlerOrigin read(MethodNode method) {
		if (method.visibleAnnotations == null) return null;
		for (AnnotationNode annotation : method.visibleAnnotations) {
			AnnotationNode injector = unwrap(annotation);
			Kind kind = Kind.ofAnnotation(injector.desc);
			if (kind == null && isInjector(injector.desc)) kind = Kind.UNKNOWN;
			if (kind != null) return new HandlerOrigin(kind, injector, countExtras(method));
		}
		return null;
	}

	/** MixinExtras wraps the annotation of handlers with extra parameters while it works on them. */
	private static AnnotationNode unwrap(AnnotationNode annotation) {
		if (!annotation.desc.endsWith("/SugarWrapper;") || annotation.values == null) return annotation;
		for (Object value : annotation.values) {
			if (value instanceof AnnotationNode original) return original;
		}
		return annotation;
	}

	private static boolean isInjector(String desc) {
		return InjectionInfo.getRegisteredAnnotations().stream().anyMatch(type -> Type.getDescriptor(type).equals(desc));
	}

	private static int countExtras(MethodNode method) {
		if (method.invisibleParameterAnnotations == null) return 0;
		int extras = 0;
		for (List<AnnotationNode> parameter : method.invisibleParameterAnnotations) {
			if (parameter != null && parameter.stream().anyMatch(annotation -> annotation.desc.contains("/mixinextras/sugar/"))) extras++;
		}
		return extras;
	}
}
