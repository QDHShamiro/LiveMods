package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/**
 * The game fills many lists in static methods that run once at its start, one calls the next. A mod that joins later has
 * missed them all, so its hooks from there run before it starts. Nothing of the game itself happens again.
 */
public final class MissedBoot {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String NOTHING = "()V";
	private static final Set<String> ROOTS = new LinkedHashSet<>();
	private static final List<Hook> MISSED = new ArrayList<>();
	/** The methods as {@code class.name} in the order in which the game calls them. Empty until somebody needs it. */
	private static Set<String> methods = Set.of();

	/** @param place in the order of the game */
	record Hook(MissedStart.Hook name, String type, MethodHandle code, int place) {
		private void run() {
			try {
				code.invokeWithArguments(LateObjects.arguments(code, null, null));
			} catch (Throwable e) {
				LOG.warn("{} of {} does not work in a running game", name.name(), name.mod(), e);
				MissedStart.skipped(type, name);
			}
		}
	}

	private MissedBoot() {
	}

	/** Tells which classes start all the others. */
	public static synchronized void know(Class<?>... roots) {
		for (Class<?> root : roots) ROOTS.add(Type.getInternalName(root));
		methods = Set.of();
	}

	private static synchronized Set<String> methods() {
		if (!methods.isEmpty() || ROOTS.isEmpty()) return methods;
		Set<String> found = new LinkedHashSet<>();
		Map<String, ClassNode> read = new HashMap<>();
		for (String root : ROOTS) {
			ClassNode node = read(root, read);
			if (node == null) continue;
			Set<String> inner = new HashSet<>();
			for (MethodNode method : node.methods) calls(method).stream().filter(call -> call.owner.equals(root)).forEach(call -> inner.add(call.name));
			for (MethodNode method : node.methods) {
				if (isStep(method) && (method.access & Opcodes.ACC_PUBLIC) != 0 && !inner.contains(method.name)) follow(node, method, read, found);
			}
		}
		return methods = found;
	}

	private static ClassNode read(String name, Map<String, ClassNode> read) {
		return read.computeIfAbsent(name, key -> {
			try {
				return Reshaper.read(Members.code(key), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			} catch (NotLiveException notThere) {
				return null;
			}
		});
	}

	private static void follow(ClassNode node, MethodNode method, Map<String, ClassNode> read, Set<String> found) {
		if (!found.add(node.name + '.' + method.name)) return;
		for (MethodInsnNode call : calls(method)) {
			ClassNode owner = read(call.owner, read);
			MethodNode next = owner == null ? null : Members.method(owner, call.name, call.desc);
			if (next != null) follow(owner, next, read, found);
		}
	}

	private static List<MethodInsnNode> calls(MethodNode method) {
		List<MethodInsnNode> calls = new ArrayList<>();
		for (AbstractInsnNode insn : method.instructions) {
			if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && call.desc.equals(NOTHING)) calls.add(call);
		}
		return calls;
	}

	private static boolean isStep(MethodNode method) {
		return (method.access & Opcodes.ACC_STATIC) != 0 && method.desc.equals(NOTHING) && !method.name.equals(MissedStart.METHOD);
	}

	/** Whether all places of the hook are over by now, and it does nothing but run its own code. */
	static boolean canRun(Class<?> type, MethodNode hook) {
		if ((hook.access & Opcodes.ACC_STATIC) == 0 || !LateObjects.isPlain(hook) || !LateObjects.readsOnly(hook, desc -> false)) return false;
		Set<String> mine = of(type);
		if (mine.isEmpty()) return false;
		List<String> targets = Annotations.getValue(Annotations.getVisible(hook, Inject.class), "method", true);
		return !targets.isEmpty() && targets.stream().map(MissedBoot::nameOnly).allMatch(mine::contains) && !mentionsLocals(hook);
	}

	/** Such a hook gets values from the middle of the method. */
	private static boolean mentionsLocals(MethodNode hook) {
		if (hook.visibleParameterAnnotations == null && hook.invisibleParameterAnnotations == null) return false;
		return hasAny(hook.visibleParameterAnnotations) || hasAny(hook.invisibleParameterAnnotations);
	}

	private static boolean hasAny(List<AnnotationNode>[] parameters) {
		if (parameters == null) return false;
		for (List<AnnotationNode> each : parameters) {
			if (each != null && !each.isEmpty()) return true;
		}
		return false;
	}

	/** @param target like {@code bootstrap} or {@code Lsome/Type;bootstrap()V} */
	private static String nameOnly(String target) {
		int start = target.indexOf(';') + 1;
		int end = target.indexOf('(', start);
		return target.substring(start, end < 0 ? target.length() : end);
	}

	private static Set<String> of(Class<?> type) {
		String start = Type.getInternalName(type) + '.';
		return methods().stream().filter(each -> each.startsWith(start)).map(each -> each.substring(start.length())).collect(Collectors.toSet());
	}

	/**
	 * @param node   the class with the new mods
	 * @param isHook whether a method with this name and desc is one of the hooks
	 * @return the hooks in the order in which the game would have called them, with the place of their method
	 */
	static Map<String, Integer> order(ClassNode node, Predicate<String> isHook) {
		Map<String, Integer> order = new LinkedHashMap<>();
		int place = 0;
		for (String each : methods()) {
			place++;
			if (!each.startsWith(node.name + '.')) continue;
			MethodNode method = Members.method(node, each.substring(node.name.length() + 1), NOTHING);
			if (method == null) continue;
			for (AbstractInsnNode insn : method.instructions) {
				if (insn instanceof MethodInsnNode call && call.owner.equals(node.name) && isHook.test(call.name + call.desc)) order.putIfAbsent(call.name + call.desc, place);
			}
		}
		return order;
	}

	static synchronized void add(List<Hook> hooks) {
		MISSED.addAll(hooks);
	}

	/** Runs what these mods have missed, each hook only once. */
	public static void run(Set<String> mods) {
		List<Hook> mine;
		synchronized (MissedBoot.class) {
			mine = MISSED.stream().filter(hook -> mods.contains(hook.name.mod())).sorted(Comparator.comparingInt(Hook::place)).toList();
			MISSED.removeAll(mine);
		}
		mine.forEach(Hook::run);
	}
}
