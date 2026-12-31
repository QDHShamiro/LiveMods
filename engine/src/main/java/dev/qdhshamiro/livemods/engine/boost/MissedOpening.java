package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/**
 * What mods do when the game is ready for the player, and when a world opens. The first is always over. If one is open already when a mod joins, its hooks from there run once, in the order in
 * which the game would have called them. Nothing of the game itself happens again.
 */
public final class MissedOpening {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final List<Place> PLACES = new ArrayList<>();
	/** Only hooks that do nothing with the menu itself are of use without it. */
	private static final Set<Class<?>> MENUS = new HashSet<>();
	private static final List<Hook> MISSED = new ArrayList<>();

	/**
	 * A method that opens a world. It is found by what it gets, because its name is another one in every version.
	 *
	 * @param known what is still there of that
	 * @param name  null for every name
	 * @param start how the desc of the method starts
	 * @param isReady whether the game calls it once at its start and not for a world
	 */
	private record Place(Class<?> type, Class<?> known, String name, String start, boolean isReady) {
		boolean is(MethodNode method) {
			return method.desc.startsWith(start) && (name == null || name.equals(method.name));
		}
	}

	enum When {
		/** When the game has loaded everything. */
		READY,
		/** Before the game puts the world into its field. */
		EARLY,
		LATE
	}

	record Hook(MissedStart.Hook name, Class<?> type, MethodHandle code, When when) {
		private void run(Object object, Object known) {
			try {
				code.invokeWithArguments(LateObjects.arguments(code, object, known));
			} catch (Throwable e) {
				LOG.warn("{} of {} does not work in a running game", name.name(), name.mod(), e);
				MissedStart.skipped(type.getSimpleName(), name);
			}
		}
	}

	/** The hooks in the methods of one class, by name and desc. */
	record Order(Set<String> ready, Set<String> early, Set<String> late) {
	}

	private final List<Hook> hooks;

	private MissedOpening(List<Hook> hooks) {
		this.hooks = hooks;
	}

	/**
	 * Tells where the game opens a world.
	 *
	 * @param known which of the first arguments {@link #run} can give
	 * @param first the first arguments of the methods
	 */
	public static void know(Class<?> type, Class<?> known, Class<?>... first) {
		PLACES.add(new Place(type, known, null, Stream.of(first).map(Type::getDescriptor).collect(Collectors.joining("", "(", "")), false));
	}

	/**
	 * Tells where an object gets its world ready on its own. The hooks from there get the object and nothing else.
	 *
	 * @param name of a method that takes nothing, as the running game calls it
	 */
	public static void knowOwn(Class<?> type, String name) {
		PLACES.add(new Place(type, type, name, "()V", false));
	}

	/** Tells which class starts the game. When all is loaded, its methods get a note about that. Its class was inside of this one until it got a place next to it. */
	public static void knowReady(Class<?> type) {
		String name = Type.getInternalName(type);
		PLACES.add(new Place(type, type, null, "(L" + name + '$', true));
		PLACES.add(new Place(type, type, null, "(L" + name.substring(0, name.lastIndexOf('/') + 1) + "GameLoadCookie;", true));
	}

	/** Tells which class shows the menu before the first world, and which method fills it. */
	public static void knowMenu(Class<?> type, String name) {
		PLACES.add(new Place(type, type, name, "()V", true));
		MENUS.add(type);
	}

	/** Whether the hook can run later. It must not need anything that is gone by then. */
	static boolean canRun(Class<?> type, MethodNode hook) {
		if (MENUS.contains(type) && usesItself(hook)) return false;
		return PLACES.stream().anyMatch(place -> place.type == type && (LateObjects.isPlain(hook) || place.isReady && LateObjects.isPlainWithResult(hook)) && LateObjects.readsOnly(hook, Type.getDescriptor(place.known)::equals));
	}

	private static boolean usesItself(MethodNode hook) {
		return (hook.access & Opcodes.ACC_STATIC) == 0 && Stream.of(hook.instructions.toArray()).anyMatch(insn -> insn instanceof VarInsnNode local && local.var == 0);
	}

	/** @param isHook whether a method with this name and desc is one of the hooks */
	static Order order(Class<?> type, ClassNode node, Predicate<String> isHook) {
		Order order = new Order(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
		for (Place place : PLACES) {
			if (place.type == type) new Walk(node, place, isHook, order).run();
		}
		return order;
	}

	/** Goes through the methods like the game does. */
	private static final class Walk {
		private final ClassNode node;
		private final Place place;
		private final Predicate<String> isHook;
		private final Order order;
		private final List<MethodNode> methods;
		private final Set<MethodNode> seen = new HashSet<>();
		/** Before the world is in its field. */
		private boolean isEarly;

		Walk(ClassNode node, Place place, Predicate<String> isHook, Order order) {
			this.node = node;
			this.place = place;
			this.isHook = isHook;
			this.order = order;
			methods = node.methods.stream().filter(method -> place.is(method) && Rebuild.mixinOf(method.visibleAnnotations) == null).toList();
		}

		void run() {
			Set<MethodNode> inner = new HashSet<>();
			for (MethodNode method : methods) {
				for (AbstractInsnNode insn : method.instructions) {
					MethodNode called = called(insn);
					if (called != method) inner.add(called);
				}
			}
			for (MethodNode method : methods) {
				if (inner.contains(method)) continue;
				isEarly = Stream.of(method.instructions.toArray()).anyMatch(this::isEntry);
				follow(method);
			}
		}

		private void follow(MethodNode method) {
			if (!seen.add(method)) return;
			for (AbstractInsnNode insn : method.instructions) {
				MethodNode called = called(insn);
				if (called != null) follow(called);
				else if (isEntry(insn)) isEarly = false;
				else if (insn instanceof MethodInsnNode call && call.owner.equals(node.name) && isHook.test(call.name + call.desc)) (place.isReady ? order.ready : isEarly ? order.early : order.late).add(call.name + call.desc);
			}
		}

		private MethodNode called(AbstractInsnNode insn) {
			if (!(insn instanceof MethodInsnNode call) || !call.owner.equals(node.name)) return null;
			return methods.stream().filter(method -> method.name.equals(call.name) && method.desc.equals(call.desc)).findFirst().orElse(null);
		}

		private boolean isEntry(AbstractInsnNode insn) {
			return insn.getOpcode() == Opcodes.PUTFIELD && insn instanceof FieldInsnNode field && field.owner.equals(node.name) && field.desc.equals(Type.getDescriptor(place.known));
		}
	}

	static void add(List<Hook> hooks) {
		MISSED.addAll(hooks);
	}

	/** Takes what these mods have missed. If no world is open, that is nothing: the game will call them. */
	public static MissedOpening of(BitSet gates) {
		List<Hook> hooks = MISSED.stream().filter(hook -> gates.get(hook.name.gate())).toList();
		MISSED.removeAll(hooks);
		return new MissedOpening(hooks);
	}

	/** Whether one of the hooks belongs into this class. */
	public boolean isFor(Class<?> type) {
		return hooks.stream().anyMatch(hook -> hook.type == type);
	}

	/** Runs what these mods have missed when the game had loaded everything. */
	public void ready(Object game) {
		hooks.stream().filter(hook -> hook.when == When.READY && hook.type.isInstance(game)).forEach(hook -> hook.run(game, game));
	}

	/**
	 * Runs the hooks in the class of this object, in the thread that works with it. The mods have to be on.
	 *
	 * @param known what they get
	 * @param enter puts it into the object, where only the later hooks find it
	 */
	public void run(Object object, Object known, Runnable enter) {
		List<Hook> mine = hooks.stream().filter(hook -> hook.type.isInstance(object)).toList();
		mine.stream().filter(hook -> hook.when == When.EARLY).forEach(hook -> hook.run(object, known));
		enter.run();
		mine.stream().filter(hook -> hook.when == When.LATE).forEach(hook -> hook.run(object, known));
	}
}
