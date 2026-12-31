package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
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
	private static final String WRAPPED = "$mixinextras$wrapped";
	private static final Set<String> ROOTS = new LinkedHashSet<>();
	private static final List<Hook> MISSED = new ArrayList<>();
	/** The methods as {@code class.name} in the order in which the game calls them. Empty until somebody needs it. */
	private static Set<String> methods = Set.of();
	private static final List<Class<?>> LISTS = new ArrayList<>();
	/** By {@code class.name} the lists that such a method gets. */
	private static final Map<String, Filled> FILLED = new HashMap<>();

	/**
	 * A list of the game.
	 *
	 * @param desc of the method that fills it
	 */
	private record Filled(String desc, Callable<?> list) {
		String argument() {
			return Type.getArgumentTypes(desc)[0].getDescriptor();
		}
	}

	/** @param place in the order of the game */
	record Hook(MissedStart.Hook name, String type, MethodHandle code, int place, String method) {
		private void run() {
			try {
				Filled filled = FILLED.get(method);
				code.invokeWithArguments(LateObjects.arguments(code, null, filled == null ? null : filled.list().call()));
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

	/** Tells which classes keep lists in static fields and give each one to the method that fills it. That happens after all the others. */
	public static synchronized void knowLists(Class<?>... owners) {
		LISTS.addAll(List.of(owners));
		methods = Set.of();
	}

	/** Tells which class has filled a list that is in no static field, but only went to its static method. */
	public static synchronized void knowList(Class<?> filler, Object list) {
		for (Method method : filler.getDeclaredMethods()) {
			String desc = Type.getMethodDescriptor(method);
			if (Modifier.isStatic(method.getModifiers()) && isFilling(desc) && method.getParameterTypes()[0].isInstance(list)) {
				FILLED.put(Type.getInternalName(filler) + '.' + method.getName(), new Filled(desc, () -> list));
			}
		}
		methods = Set.of();
	}

	private static synchronized Set<String> methods() {
		if (!methods.isEmpty() || ROOTS.isEmpty() && LISTS.isEmpty() && FILLED.isEmpty()) return methods;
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
		for (Class<?> owner : LISTS) {
			ClassNode node = read(Type.getInternalName(owner), read);
			if (node != null) findLists(owner, node);
		}
		found.addAll(FILLED.keySet());
		return methods = found;
	}

	/** The start of the class names the method and puts the list into its field right after that. */
	private static void findLists(Class<?> owner, ClassNode node) {
		MethodNode start = Members.method(node, MissedStart.METHOD, NOTHING);
		if (start == null) return;
		Handle fills = null;
		for (AbstractInsnNode insn : start.instructions) {
			if (insn instanceof InvokeDynamicInsnNode dynamic) {
				for (Object value : dynamic.bsmArgs) {
					if (value instanceof Handle handle && handle.getTag() == Opcodes.H_INVOKESTATIC && isFilling(handle.getDesc())) fills = handle;
				}
			} else if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTSTATIC) {
				if (fills != null && !fills.getOwner().equals(node.name)) FILLED.put(fills.getOwner() + '.' + fills.getName(), new Filled(fills.getDesc(), () -> read(owner, field.name)));
				fills = null;
			}
		}
	}

	private static Object read(Class<?> owner, String field) throws ReflectiveOperationException {
		Field list = owner.getDeclaredField(field);
		list.setAccessible(true);
		return list.get(null);
	}

	private static boolean isFilling(String desc) {
		return Type.getReturnType(desc) == Type.VOID_TYPE && Type.getArgumentTypes(desc).length == 1;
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
		if ((hook.access & Opcodes.ACC_STATIC) == 0) return false;
		List<String> targets = LateObjects.isPlain(hook) ? Annotations.getValue(Annotations.getVisible(hook, Inject.class), "method", true) : WrappedCall.methods(hook);
		if (targets == null) return false;
		Set<String> mine = of(type);
		if (mine.isEmpty()) return false;
		return !targets.isEmpty() && targets.stream().map(MissedBoot::nameOnly).allMatch(mine::contains) && !mentionsLocals(hook)
				&& targets.stream().allMatch(target -> LateObjects.readsOnly(hook, desc -> isList(type, nameOnly(target), desc)));
	}

	private static boolean isList(Class<?> type, String method, String desc) {
		Filled filled = FILLED.get(Type.getInternalName(type) + '.' + method);
		return filled != null && filled.argument().equals(desc);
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
			Filled filled = FILLED.get(each);
			String name = each.substring(node.name.length() + 1);
			String desc = filled == null ? NOTHING : filled.desc;
			for (MethodNode method : node.methods) {
				// with a hook around it, the method itself has moved
				if (!method.desc.equals(desc) || !method.name.equals(name) && !method.name.startsWith(name + WRAPPED)) continue;
				for (AbstractInsnNode insn : method.instructions) {
					if (insn instanceof MethodInsnNode call && call.owner.equals(node.name) && isHook.test(call.name + call.desc)) order.putIfAbsent(call.name + call.desc, place);
				}
			}
		}
		return order;
	}

	/** @return the method of {@link #order} at this place */
	static String at(int place) {
		return List.copyOf(methods()).get(place - 1);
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
