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
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

/**
 * What mods do when the game creates one of the objects it only creates once. Those are there already when a mod joins, so
 * its hook runs on them right after the mod went on. That is the same if the hook waits until the object is finished.
 * Everything else needs a look at the mod, so those hooks are here by name. The same goes for the world that is open right
 * now, only that a mod which cannot have it like this gets the next one.
 */
public final class LateObjects {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String CALLBACK = Type.getDescriptor(CallbackInfo.class);

	/** Hooks in the middle of a constructor that work just as well on the finished object. */
	static final Set<String> ALSO_LATER = new HashSet<>(List.of(
			// tells the mod itself that the game has a list of what loads files, before the loading screen comes
			"mezz.jei.fabric.mixin.MinecraftMixin.beforeInitialResourceReload",
			// remember a part of the game or add to what loads files
			"ca.fxco.moreculling.mixin.Minecraft_managersMixin.moreculling$onBakedModelManagerInitialized",
			"ca.fxco.moreculling.mixin.Minecraft_managersMixin.moreculling$onBlockRenderManagerInitialized",
			"ca.fxco.moreculling.mixin.Minecraft_registerReloadListenersMixin.moreculling$onBlockRenderManagerInitialized",
			// nobody can add to its lists from here on, and all mods have started
			"io.wispforest.owo.mixin.MinecraftMixin.afterFabricHook",
			"io.wispforest.owo.mixin.MinecraftMixin.afterQuiltHook",
			// creates what the mod itself draws with, for a window that has to be there
			"io.wispforest.owo.mixin.ui.MinecraftMixin.initBlurRenderer",
			// adds a renderer next to those of the game
			"fi.dy.masa.malilib.mixin.render.MixinGameRenderer.malilib_injectSpecialGuiRenderer",
			// waits for the end of the loading screen, which is long over
			"dev.isxander.zoomify.mixins.hooks.MinecraftClientMixin.onReloadResources",
			// look up a folder in what the launcher has said
			"com.minelittlepony.common.mixin.MixinMinecraftClient.onInit",
			"com.illusivesoulworks.spectrelib.mixin.SpectreLibMixinMinecraft.spectrelib$init"));

	/** Hooks that have nothing to do any more. */
	static final Set<String> OVER = new HashSet<>(List.of(
			// the loading screen at the start of the game
			"org.redlance.dima_dencep.mods.rrls.mixins.MinecraftClientMixin.rrls$init",
			// how the window comes up in tests of the mod
			"de.keksuccino.fancymenu.mixin.mixins.common.client.MixinWindow.wrap_glfwDefaultWindowHints_FancyMenu",
			"de.keksuccino.fancymenu.mixin.mixins.common.client.MixinWindow.modify_isFullscreen_FancyMenu",
			// the files in assets/livemods/libraries take care of these, also for mods that need the library and come later
			"fi.dy.masa.malilib.mixin.client.MixinMinecraft.malilib_onPreGameInit",
			"fi.dy.masa.malilib.mixin.client.MixinMinecraft.malilib_onInitComplete",
			"fuzs.puzzleslib.fabric.mixin.client.MinecraftFabricMixin.init"));

	/** Fields that nobody but their own object looks at, and each time anew. Internal names of old and new versions of the game. */
	static final Set<String> OWN_PARTS = new HashSet<>(List.of(
			// where packs come from
			"net/minecraft/class_3283.field_14227", "net/minecraft/server/packs/repository/PackRepository.sources"));

	/** Types in the order in which the game creates them. */
	private static final Set<Class<?>> TYPES = new LinkedHashSet<>();
	/** Types whose objects come and go but are there for long. A parent comes before its children. */
	private static final Set<Class<?>> PASSING = new LinkedHashSet<>();
	private static final Map<String, Supplier<?>> VALUES = new HashMap<>();
	private static final List<Missed> MISSED = new ArrayList<>();
	private static Supplier<Stream<?>> owners = Stream::empty;

	/** A hook that has not run on objects from before its mod. */
	record Missed(int gate, Class<?> type, String hook, MethodHandle code) {
		void run(Object object) throws Throwable {
			code.invokeWithArguments(arguments(code, object));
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

	/** Tells what a hook gets if it asks for something of this type. */
	public static <T> void value(Class<T> type, Supplier<? extends T> value) {
		VALUES.put(Type.getDescriptor(type), value);
	}

	private LateObjects() {
	}

	static boolean isThereForGood(Class<?> type) {
		return TYPES.contains(type);
	}

	static boolean comesAndGoes(Class<?> type) {
		return PASSING.contains(type);
	}

	/**
	 * @param type  internal name of the class with the constructor
	 * @param isNew whether a class belongs to the new mods
	 * @return whether this hook into the constructor works just as well on the finished object
	 */
	static boolean canWait(String type, ClassNode mixin, MethodNode hook, Predicate<String> isNew) {
		if (isOver(mixin, hook)) return true;
		return (ALSO_LATER.contains(name(mixin, hook)) || isAtTheEnd(hook) && !replacesParts(type, mixin, hook, isNew)) && hasAllValues(hook);
	}

	static boolean isOver(ClassNode mixin, MethodNode hook) {
		return OVER.contains(name(mixin, hook));
	}

	private static String name(ClassNode mixin, MethodNode hook) {
		return mixin.name.replace('/', '.') + '.' + hook.name;
	}

	private static boolean isAtTheEnd(MethodNode hook) {
		AnnotationNode inject = Annotations.getVisible(hook, Inject.class);
		if (inject == null || !hook.desc.endsWith(CALLBACK + ")V")) return false;
		if (Annotations.getValue(inject, "locals") != null || Annotations.getValue(inject, "slice") != null || Annotations.getValue(inject, "cancellable", Boolean.FALSE)) return false;
		List<String> methods = Annotations.getValue(inject, "method", true);
		if (methods.isEmpty() || !methods.stream().allMatch(method -> method.startsWith("<init>"))) return false;
		for (AnnotationNode at : Annotations.<AnnotationNode>getValue(inject, "at", true)) {
			String place = Annotations.getValue(at, "value");
			if (!"RETURN".equals(place) && !"TAIL".equals(place) || Annotations.getValue(at, "shift") != null) return false;
		}
		return true;
	}

	/**
	 * @param type  internal name of the class with the constructor
	 * @param isNew whether a class belongs to the new mods
	 * @return whether the hook fills a field that the mod has for every object. Objects from before the mod can still get it, see {@link Slots}
	 */
	static boolean fills(String type, ClassNode mixin, MethodNode hook, Predicate<String> isNew) {
		if (!isAtTheEnd(hook) || !hasAllValues(hook) || replacesParts(type, mixin, hook, isNew)) return false;
		return writes(mixin, hook).stream().anyMatch(field -> field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(mixin.name) && !isShadow(mixin, field));
	}

	/** Others have taken what was in a field of the game long ago, and would go on with that. */
	private static boolean replacesParts(String type, ClassNode mixin, MethodNode hook, Predicate<String> isNew) {
		return writes(mixin, hook).stream().anyMatch(field -> field.owner.equals(mixin.name)
				? isShadow(mixin, field) && !OWN_PARTS.contains(type + '.' + field.name) : !isNew.test(field.owner));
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

	private static boolean isShadow(ClassNode mixin, FieldInsnNode wanted) {
		return mixin.fields.stream().noneMatch(field -> field.name.equals(wanted.name) && field.desc.equals(wanted.desc) && Annotations.getVisible(field, Shadow.class) == null);
	}

	private static void follow(ClassNode mixin, String name, String desc, Set<MethodNode> seen, Deque<MethodNode> open) {
		MethodNode method = Members.method(mixin, name, desc);
		if (method != null && seen.add(method)) open.add(method);
	}

	/** What the game gave to the constructor is mostly gone. That is only fine if the hook does not look at it. */
	private static boolean hasAllValues(MethodNode hook) {
		Set<Integer> read = new HashSet<>();
		for (AbstractInsnNode insn : hook.instructions) {
			if (insn instanceof VarInsnNode local) read.add(local.var);
		}
		int slot = (hook.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
		for (Type argument : Type.getArgumentTypes(hook.desc)) {
			if (read.contains(slot) && !argument.getDescriptor().equals(CALLBACK) && !isKnown(argument.getDescriptor())) return false;
			slot += argument.getSize();
		}
		return true;
	}

	private static boolean isKnown(String desc) {
		return VALUES.containsKey(desc) || TYPES.stream().anyMatch(type -> Type.getDescriptor(type).equals(desc));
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
		run(take(TYPES, gates), LateObjects::objects);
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
		List<Missed> hooks = types.stream().flatMap(type -> MISSED.stream().filter(hook -> hook.type() == type && gates.get(hook.gate()))).toList();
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

	private static List<Object> arguments(MethodHandle code, Object object) {
		List<Object> values = new ArrayList<>();
		for (Class<?> type : code.type().parameterList()) {
			if (values.isEmpty() && type.isInstance(object)) values.add(object);
			else if (type == CallbackInfo.class) values.add(new CallbackInfo("<init>", false));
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
