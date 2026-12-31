package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.Shadow;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/**
 * What mods do when the game creates one of the objects it only creates once. Those are there already when a mod joins, so
 * its hook runs on them right after the mod went on. A hook that changes how such an object is created comes too late, and
 * {@link MissedStart} remembers that for the player. The same goes for the world that is open right now, only that a mod
 * which cannot have it like this gets the next one.
 */
public final class LateObjects {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String CALLBACK = Type.getDescriptor(CallbackInfo.class);
	private static final String INJECT = Type.getDescriptor(Inject.class);

	/** Hooks that have nothing to do any more. */
	static final Set<String> OVER = new HashSet<>(List.of(
			// the loading screen at the start of the game
			"org.redlance.dima_dencep.mods.rrls.mixins.MinecraftClientMixin.rrls$init",
			// how the window comes up in tests of the mod
			"de.keksuccino.fancymenu.mixin.mixins.common.client.MixinWindow.wrap_glfwDefaultWindowHints_FancyMenu",
			"de.keksuccino.fancymenu.mixin.mixins.common.client.MixinWindow.modify_isFullscreen_FancyMenu",
			// the files in assets/livemods/libraries take care of these, also for mods that need the library and come later
			"com.supermartijn642.core.mixin.MinecraftMixin.beforeInit",
			"fi.dy.masa.malilib.mixin.client.MixinMinecraft.malilib_onPreGameInit",
			"fi.dy.masa.malilib.mixin.client.MixinMinecraft.malilib_onInitComplete",
			"fuzs.puzzleslib.fabric.mixin.client.MinecraftFabricMixin.init"));

	/** Types in the order in which the game creates them. */
	private static final Set<Class<?>> TYPES = new LinkedHashSet<>();
	/** Types whose objects come and go but are there for long. A parent comes before its children. */
	private static final Set<Class<?>> PASSING = new LinkedHashSet<>();
	/** Classes with a method that the game only calls once, and what that is called. */
	private static final Map<Class<?>, String> CALLS = new HashMap<>();
	/** Those of {@link #CALLS} whose method belongs to an object. */
	private static final Set<Class<?>> STEPS = new HashSet<>();
	/** Those of {@link #STEPS} whose method only returns when the game ends. */
	private static final Set<Class<?>> ENDLESS = new HashSet<>();
	private static final Map<String, Supplier<?>> VALUES = new HashMap<>();
	/** By class and type of the argument. */
	private static final Map<String, Supplier<?>> GIVEN = new HashMap<>();
	private static final List<Missed> MISSED = new ArrayList<>();
	private static Supplier<Stream<?>> owners = Stream::empty;

	/**
	 * A hook that has not run on objects from before its mod.
	 *
	 * @param turn hooks with a lower one come first, see {@link Turns}
	 */
	record Missed(int gate, Class<?> type, int turn, String hook, MethodHandle code, List<KeptField.Reader> kept) {
		void run(Object object) throws Throwable {
			List<Object> values = arguments(code, object, null);
			int first = values.size() - kept.size();
			for (int i = 0; i < kept.size(); i++) {
				if (kept.get(i) != null) values.set(first + i, kept.get(i).read(object));
			}
			code.invokeWithArguments(values);
		}
	}

	/**
	 * Tells which classes the game creates only once, at the start.
	 *
	 * @param holders the objects that have the others in their fields, may contain null
	 * @param types   in the order in which the game creates them
	 */
	public static void know(Supplier<Stream<?>> holders, Class<?>... types) {
		owners = holders;
		TYPES.addAll(List.of(types));
	}

	/**
	 * Tells which classes the game creates again and again, but keeps each object for long.
	 *
	 * @param types a parent before its children
	 */
	public static void knowPassing(Class<?>... types) {
		PASSING.addAll(List.of(types));
	}

	/** Tells which classes the game starts only when all mods are ready. Their hooks work with what the mods have prepared. */
	public static void knowLast(Class<?>... types) {
		for (Class<?> type : types) MissedStart.LAST.add(Type.getInternalName(type));
	}

	/** Does what these mods want to do at the start of such classes. They have started themselves and are still off. */
	public static void runLast(Set<String> mods) {
		Finals.hold();
		try {
			MissedStart.runLast(mods);
		} finally {
			Finals.release();
		}
	}

	/** Tells which of the types from {@link #know} has no objects but a static method that the game only calls once, at the start. */
	public static void knowCall(Class<?> type, String method) {
		CALLS.put(type, method);
	}

	/**
	 * Tells which method of a type from {@link #know} its objects only call while they are created. A hook that cannot run
	 * later does not count as missing, because the player can still make the game call the method.
	 */
	public static void knowStep(Class<?> type, String method) {
		CALLS.put(type, method);
		STEPS.add(type);
	}

	/** Like {@link #knowStep}, for a method that runs until the game ends. Only a hook at its start has missed something. */
	public static void knowEndless(Class<?> type, String method) {
		knowStep(type, method);
		ENDLESS.add(type);
	}

	static boolean isStep(Class<?> type) {
		return STEPS.contains(type);
	}

	/** Tells what a hook gets if it asks for something of this type. */
	public static <T> void value(Class<T> type, Supplier<? extends T> value) {
		VALUES.put(Type.getDescriptor(type), value);
	}

	/** Tells that objects of this type never change. If the game makes one again, those who have the old one get what the new one does. */
	public static void knowWorker(Class<?> type) {
		Finals.knowWorker(type);
	}

	/** Tells what the constructor of a class gets as its only argument of this type and does not keep. */
	public static <T> void given(Class<?> owner, Class<T> type, Supplier<? extends T> value) {
		GIVEN.put(Type.getInternalName(owner) + Type.getDescriptor(type), value);
	}

	static boolean isGiven(String owner, Type type) {
		return GIVEN.containsKey(owner + type.getDescriptor());
	}

	static Object givenTo(String owner, String desc) {
		return GIVEN.get(owner + desc).get();
	}

	/** @return what an object of the game has in a field of a mod, also if Java does not know that field */
	public static Object read(Object owner, String field) throws ReflectiveOperationException {
		return FieldsByName.read(owner, field);
	}

	/** Gives an object of the game what a mod would have put into its own field when the game made it. */
	public static void write(Object owner, String field, Object value) throws ReflectiveOperationException {
		FieldsByName.write(owner, field, value);
	}

	private LateObjects() {
	}

	static boolean isThereForGood(Class<?> type) {
		return TYPES.contains(type);
	}

	/** @param name internal name of a class */
	static boolean isThereForGood(String name) {
		return TYPES.stream().anyMatch(type -> Type.getInternalName(type).equals(name));
	}

	static boolean comesAndGoes(Class<?> type) {
		return PASSING.contains(type);
	}

	/**
	 * Whether the hook can run on the finished object instead. It only gets what is still there, and what it changes in the
	 * object is what the game goes on with.
	 *
	 * @param kept where the object itself still has what the hook gets, see {@link KeptField}
	 */
	static boolean canWait(MethodNode hook, List<KeptField> kept) {
		return isInConstructor(hook) && hasAllValues(hook, kept);
	}

	/** @return the method that the game will not call again, or null */
	static String calledOnce(Class<?> type) {
		return CALLS.get(type);
	}

	/** Whether the hook is only in this method, and can do its work without what that got. */
	static boolean canWaitForCall(Class<?> type, MethodNode hook, String name) {
		if (ENDLESS.contains(type) && !isAtTheStart(hook)) return false;
		if (!isPlain(hook) || !readsOnly(hook, LateObjects::isKnown)) return false;
		List<String> methods = Annotations.getValue(Marks.of(hook, INJECT), "method", true);
		return !methods.isEmpty() && methods.stream().allMatch(method -> method.equals(name) || method.startsWith(name + '('));
	}

	private static boolean isAtTheStart(MethodNode hook) {
		AnnotationNode inject = Marks.of(hook, INJECT);
		return inject != null && Annotations.<AnnotationNode>getValue(inject, "at", true).stream().allMatch(at -> "HEAD".equals(Annotations.getValue(at, "value")));
	}

	/** Whether the game only calls this method when it creates an object, or only once at all. */
	static boolean isOnlyAtTheStart(Class<?> type, MethodNode method) {
		if (method.name.equals("<init>")) return true;
		String once = CALLS.get(type);
		// if a mod wraps the whole method, its code moves to one with such a name
		return once != null && (method.name.equals(once) || method.name.startsWith(once + "$mixinextras$wrapped$"));
	}

	static boolean isOver(ClassNode mixin, MethodNode hook) {
		return OVER.contains(name(mixin, hook));
	}

	private static String name(ClassNode mixin, MethodNode hook) {
		return mixin.name.replace('/', '.') + '.' + hook.name;
	}

	/** One that only runs code and changes nothing about how the game goes on. */
	static boolean isPlain(MethodNode hook) {
		AnnotationNode inject = Marks.of(hook, INJECT);
		if (inject == null || !hook.desc.endsWith(CALLBACK + ")V")) return false;
		// some ask for the locals and then take none, those would come after the callback
		return !Annotations.getValue(inject, "cancellable", Boolean.FALSE);
	}

	/** Like {@link #isPlain}, but in a method that gives something back. The hook must not look at that. */
	static boolean isPlainWithResult(MethodNode hook) {
		AnnotationNode inject = Marks.of(hook, INJECT);
		return inject != null && hook.desc.endsWith(Type.getDescriptor(CallbackInfoReturnable.class) + ")V") && !Annotations.getValue(inject, "cancellable", Boolean.FALSE);
	}

	/** Like {@link #isPlain}, but after the callback it may ask for some of what the constructor gets. */
	private static boolean isPlainInConstructor(MethodNode hook) {
		AnnotationNode inject = Marks.of(hook, INJECT);
		if (inject == null || Annotations.getValue(inject, "cancellable", Boolean.FALSE)) return false;
		List<Type> arguments = List.of(Type.getArgumentTypes(hook.desc));
		int callback = arguments.indexOf(Type.getType(CALLBACK));
		if (callback < 0) return false;
		for (int i = callback + 1; i < arguments.size(); i++) {
			if (!isArgument(hook, i)) return false;
		}
		return true;
	}

	private static boolean isArgument(MethodNode hook, int index) {
		return Marks.ofParameter(hook, index).stream().anyMatch(each -> each.desc.endsWith("/mixinextras/sugar/Local;") && Annotations.getValue(each, "argsOnly", Boolean.FALSE));
	}

	private static boolean isInConstructor(MethodNode hook) {
		List<String> methods = isPlainInConstructor(hook) ? Annotations.getValue(Marks.of(hook, INJECT), "method", true) : WrappedCall.places(hook);
		return methods != null && !methods.isEmpty() && methods.stream().allMatch(method -> method.startsWith("<init>"));
	}

	/** Nothing of the constructor comes after it. */
	private static boolean isAtTheEnd(MethodNode hook) {
		if (!isPlainInConstructor(hook)) return false;
		for (AnnotationNode at : Annotations.<AnnotationNode>getValue(Marks.of(hook, INJECT), "at", true)) {
			String place = Annotations.getValue(at, "value");
			if (!"RETURN".equals(place) && !"TAIL".equals(place) || Annotations.getValue(at, "shift") != null) return false;
		}
		return true;
	}

	/**
	 * @param members finds the parents of the mixin
	 * @param isNew   whether a class belongs to the new mods
	 * @return whether the hook works just as well when others have used the object for long
	 */
	static boolean canComeLate(ClassNode mixin, MethodNode hook, List<KeptField> kept, Members members, Predicate<String> isNew) {
		return canWait(hook, kept) && isAtTheEnd(hook)
				&& writes(mixin, hook).stream().noneMatch(field -> field.owner.equals(mixin.name) ? !adds(mixin, field) && !inherits(mixin, field, members) : !isNew.test(field.owner));
	}

	/**
	 * @param members finds the parents of the mixin
	 * @param isNew   whether a class belongs to the new mods
	 * @return whether the hook fills a field that the mod has for every object. Objects from before the mod can still get it, see {@link Slots}
	 */
	static boolean fills(ClassNode mixin, MethodNode hook, List<KeptField> kept, Members members, Predicate<String> isNew) {
		return canComeLate(mixin, hook, kept, members, isNew) && writes(mixin, hook).stream().anyMatch(field -> field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(mixin.name) && adds(mixin, field));
	}

	/** Whether the hook also gives a value to a static field of the mod. */
	static boolean fillsStatic(ClassNode mixin, MethodNode hook) {
		return writes(mixin, hook).stream().anyMatch(field -> field.getOpcode() == Opcodes.PUTSTATIC && field.owner.equals(mixin.name) && adds(mixin, field));
	}

	/** @return every place where the hook or something else in the mixin that it calls writes a field */
	private static List<FieldInsnNode> writes(ClassNode mixin, MethodNode hook) {
		List<FieldInsnNode> found = new ArrayList<>();
		Set<MethodNode> seen = new HashSet<>(List.of(hook));
		Deque<MethodNode> open = new ArrayDeque<>(seen);
		while (!open.isEmpty()) {
			for (AbstractInsnNode insn : open.pop().instructions) {
				if (insn instanceof FieldInsnNode field && (field.getOpcode() == Opcodes.PUTFIELD || field.getOpcode() == Opcodes.PUTSTATIC)) {
					found.add(field);
				} else if (insn instanceof MethodInsnNode call && call.owner.equals(mixin.name)) {
					follow(mixin, call.name, call.desc, seen, open);
				} else if (insn instanceof InvokeDynamicInsnNode dynamic) {
					for (Object value : dynamic.bsmArgs) {
						if (value instanceof Handle handle && handle.getOwner().equals(mixin.name)) follow(mixin, handle.getName(), handle.getDesc(), seen, open);
					}
				}
			}
		}
		return found;
	}

	/** Whether the mixin brings the field, and does not only name one of the game. */
	private static boolean adds(ClassNode mixin, FieldInsnNode wanted) {
		return mixin.fields.stream().anyMatch(field -> field.name.equals(wanted.name) && field.desc.equals(wanted.desc) && Annotations.getVisible(field, Shadow.class) == null);
	}

	/** The mixin of a child can build on the one of its parent. */
	private static boolean inherits(ClassNode mixin, FieldInsnNode wanted, Members members) {
		if (Members.field(mixin, wanted.name, wanted.desc) != null) return false;
		for (ClassNode parent = members.raw(mixin.superName); parent != null; parent = parent.superName == null ? null : members.raw(parent.superName)) {
			if (Members.field(parent, wanted.name, wanted.desc) != null) return adds(parent, wanted);
		}
		return false;
	}

	private static void follow(ClassNode mixin, String name, String desc, Set<MethodNode> seen, Deque<MethodNode> open) {
		MethodNode method = Members.method(mixin, name, desc);
		if (method != null && seen.add(method)) open.add(method);
	}

	/**
	 * Finds out when the game would have called the hooks in a class. One hook can need what another one has made, also in
	 * a class that creates the objects of the others and has a hook before that.
	 */
	static final class Turns {
		private final Class<?> type;
		private final boolean isPassing;
		/** The newest object that is there, or -1. */
		private int last;
		private boolean isCreator;

		/** @param constructor of the class, or another method that the game calls once */
		Turns(Class<?> type, MethodNode constructor) {
			this.type = type;
			isPassing = !TYPES.contains(type);
			for (AbstractInsnNode insn : constructor.instructions) {
				int created = created(insn);
				if (created < 0) continue;
				isCreator = true;
				last = created - 1;
				break;
			}
		}

		/** Goes on to the next instruction. */
		void pass(AbstractInsnNode insn) {
			last = Math.max(last, created(insn));
		}

		/** Where two hooks could have the same turn, the one of the object that was created before is the first. */
		int now() {
			return isCreator ? 2 * last + 1 : 2 * index(isPassing ? PASSING : TYPES, Type.getInternalName(type));
		}

		private int created(AbstractInsnNode insn) {
			if (isPassing || !(insn instanceof MethodInsnNode call) || call.owner.equals(Type.getInternalName(type))) return -1;
			if (call.name.equals("<init>")) return index(TYPES, call.owner);
			Type result = Type.getReturnType(call.desc);
			// one of the big objects only hands on what is there already
			return result.getSort() != Type.OBJECT || index(TYPES, call.owner) >= 0 ? -1 : index(TYPES, result.getInternalName());
		}

		private static int index(Set<Class<?>> types, String name) {
			int index = 0;
			for (Class<?> type : types) {
				if (Type.getInternalName(type).equals(name)) return index;
				index++;
			}
			return -1;
		}
	}

	/** What the game gave to the constructor is mostly gone. That is only fine if the hook does not look at it. */
	private static boolean hasAllValues(MethodNode hook, List<KeptField> kept) {
		return unknown(hook, LateObjects::isKnown).stream().allMatch(index -> kept.get(index) != null);
	}

	/** @param isKnown whether something of this type is there for the hook */
	static boolean readsOnly(MethodNode hook, Predicate<String> isKnown) {
		return unknown(hook, isKnown).isEmpty();
	}

	/** @return which arguments the hook looks at without anybody knowing them */
	private static List<Integer> unknown(MethodNode hook, Predicate<String> isKnown) {
		Set<Integer> read = new HashSet<>();
		List<VarInsnNode> handedOn = WrappedCall.handedOn(hook);
		for (AbstractInsnNode insn : hook.instructions) {
			if (insn instanceof VarInsnNode local && (handedOn == null || !handedOn.contains(local))) read.add(local.var);
		}
		List<Integer> unknown = new ArrayList<>();
		int slot = (hook.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
		int index = 0;
		for (Type argument : Type.getArgumentTypes(hook.desc)) {
			if (read.contains(slot) && !argument.getDescriptor().equals(CALLBACK) && !WrappedCall.isOperation(argument.getDescriptor()) && !isKnown.test(argument.getDescriptor())) unknown.add(index);
			slot += argument.getSize();
			index++;
		}
		return unknown;
	}

	private static boolean isKnown(String desc) {
		return VALUES.containsKey(desc) || TYPES.stream().anyMatch(type -> Type.getDescriptor(type).equals(desc));
	}

	/**
	 * Some mods have one hook for each constructor, and all of them do the same.
	 *
	 * @return the same text for two hooks of a mixin only if it does not matter which one runs
	 */
	static String work(MethodNode hook) {
		String only = hook.name + hook.desc;
		if ((hook.access & Opcodes.ACC_STATIC) != 0) return only;
		StringBuilder work = new StringBuilder();
		for (AbstractInsnNode insn : hook.instructions) {
			if (insn.getOpcode() < 0) continue;
			work.append(insn.getOpcode()).append(' ');
			if (insn instanceof VarInsnNode local) {
				if (local.var != 0) return only;
			} else if (insn instanceof FieldInsnNode field) {
				work.append(field.owner).append('.').append(field.name).append(field.desc).append(' ');
			} else if (insn instanceof MethodInsnNode call) {
				work.append(call.owner).append('.').append(call.name).append(call.desc).append(' ');
			} else if (!(insn instanceof InsnNode)) {
				return only;
			}
		}
		return work.toString();
	}

	static void add(List<Missed> hooks) {
		MISSED.addAll(hooks);
	}

	/** Whether one of these mods still waits for objects of this type. */
	public static boolean isWaiting(Class<?> type, BitSet gates) {
		return MISSED.stream().anyMatch(hook -> hook.type() == type && gates.get(hook.gate()));
	}

	/**
	 * Runs what these mods have missed on everything that the game only creates once. They have to be on.
	 *
	 * @throws IllegalStateException if a hook failed. The others have run
	 */
	public static void run(BitSet gates) {
		Finals.hold();
		try {
			MissedStart.runLater(gates);
			// a static method has no object
			run(take(TYPES, gates), type -> CALLS.containsKey(type) && !isStep(type) ? Collections.singletonList(null) : objects(type));
		} finally {
			Finals.release();
		}
	}

	/**
	 * Takes what these mods have missed on objects that come and go. They have to be on.
	 *
	 * @return runs it on such an object, in the thread that works with it, and throws the same as {@link #run}
	 */
	public static Consumer<Object> missed(BitSet gates) {
		List<Missed> hooks = take(PASSING, gates);
		return object -> run(hooks, type -> type.isInstance(object) ? List.of(object) : List.of());
	}

	private static List<Missed> take(Set<Class<?>> types, BitSet gates) {
		List<Missed> hooks = MISSED.stream().filter(hook -> types.contains(hook.type()) && gates.get(hook.gate())).sorted(Comparator.comparingInt(Missed::turn)).toList();
		MISSED.removeAll(hooks);
		return hooks;
	}

	private static void run(List<Missed> hooks, Function<Class<?>, Collection<?>> objects) {
		IllegalStateException problem = null;
		for (Missed hook : hooks) {
			for (Object object : objects.apply(hook.type())) {
				try {
					hook.run(object);
				} catch (Throwable e) {
					LOG.error("{} failed", hook.hook(), e);
					if (problem == null) problem = new IllegalStateException(hook.hook() + ": " + e, e);
					else problem.addSuppressed(e);
				}
			}
		}
		if (problem != null) throw problem;
	}

	/** @param known something that the hook gets if it asks for it, or null */
	static List<Object> arguments(MethodHandle code, Object object, Object known) {
		List<Object> values = new ArrayList<>();
		for (Class<?> type : code.type().parameterList()) {
			if (values.isEmpty() && type.isInstance(object)) values.add(object);
			else if (type == CallbackInfo.class) values.add(new CallbackInfo("<init>", false));
			else if (WrappedCall.isOperation(type.descriptorString())) values.add(WrappedCall.done(type));
			else if (type.isInstance(known)) values.add(known);
			else if (VALUES.containsKey(Type.getDescriptor(type))) values.add(VALUES.get(Type.getDescriptor(type)).get());
			else if (type.isPrimitive()) values.add(Array.get(Array.newInstance(type, 1), 0));
			else values.add(isThereForGood(type) ? objects(type).stream().findFirst().orElse(null) : null);
		}
		return values;
	}

	private static Collection<Object> objects(Class<?> type) {
		Set<Object> found = Collections.newSetFromMap(new IdentityHashMap<>());
		owners.get().filter(Objects::nonNull).forEach(owner -> {
			if (type.isInstance(owner)) found.add(owner);
			for (Class<?> each = owner.getClass(); each != null && each != Object.class; each = each.getSuperclass()) {
				for (Field field : each.getDeclaredFields()) {
					if (field.getType() == type && !Modifier.isStatic(field.getModifiers())) add(found, owner, field);
				}
			}
		});
		return found;
	}

	private static void add(Set<Object> found, Object owner, Field field) {
		try {
			field.setAccessible(true);
			Object value = field.get(owner);
			if (value != null) found.add(value);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}
}
