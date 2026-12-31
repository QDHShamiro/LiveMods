package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * For mods that look up their own fields by name, like {@code Room.class.getDeclaredField("count")}. A loaded class does
 * not have them, so they get the field of a stand-in, and what they do with it goes to {@link Slots}.
 */
final class FieldsByName {
	private static final Lookup SELF = MethodHandles.lookup();
	private static final String FIELD = "java/lang/reflect/Field";
	private static final String FIND = "getDeclaredField";
	private static final String FIND_DESC = "(Ljava/lang/String;)Ljava/lang/reflect/Field;";
	private static final String LOOKUP = "java/lang/invoke/MethodHandles$Lookup";
	/** All of them take the class, the name and the type. */
	private static final Set<String> FINDERS = Set.of("findVarHandle", "findStaticVarHandle", "findGetter", "findStaticGetter", "findSetter", "findStaticSetter");
	private static final String FINDER_DESC = "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/invoke/";
	private static final MethodHandle SEARCH;
	private static final MethodHandle FIND_ADDED;
	private static final MethodHandle IS_ADDED;
	private static final MethodHandle GET;
	private static final MethodHandle SET;

	/** Classes that nobody uses for anything but their fields. */
	private static final Map<Slots, Class<?>> STAND_INS = new ConcurrentHashMap<>();
	private static final Map<Field, Access> ADDED = new ConcurrentHashMap<>();

	/** Both take the object, also for a static field. */
	private record Access(MethodHandle getter, MethodHandle setter) {
	}

	static {
		try {
			SEARCH = SELF.findStatic(FieldsByName.class, "search", MethodType.methodType(Field.class, NoSuchFieldException.class, Class.class, String.class));
			FIND_ADDED = SELF.findStatic(FieldsByName.class, "find", MethodType.methodType(Object.class, String.class, NoSuchFieldException.class, Lookup.class, Class.class, String.class, Class.class));
			IS_ADDED = SELF.findStatic(FieldsByName.class, "isAdded", MethodType.methodType(boolean.class, Field.class));
			GET = SELF.findStatic(FieldsByName.class, "get", MethodType.methodType(Object.class, Field.class, Object.class));
			SET = SELF.findStatic(FieldsByName.class, "set", MethodType.methodType(void.class, Field.class, Object.class, Object.class));
		} catch (ReflectiveOperationException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	private FieldsByName() {
	}

	/** Whether code that mentions these things may do that. */
	static boolean concerns(Mentions mentions) {
		return mentions.types().contains(FIELD) || mentions.members().contains(FIND + FIND_DESC)
				|| FINDERS.stream().anyMatch(name -> mentions.members().contains(name + FINDER_DESC + (name.endsWith("VarHandle") ? "VarHandle;" : "MethodHandle;")));
	}

	/** Whether the call looks for a field or uses one that was found. */
	static boolean concerns(MethodInsnNode call) {
		if (call.owner.equals("java/lang/Class")) return call.name.equals(FIND) && call.desc.equals(FIND_DESC);
		if (call.owner.equals(LOOKUP)) return FINDERS.contains(call.name);
		return call.owner.equals(FIELD) && call.desc.startsWith("(Ljava/lang/Object;") && (call.name.startsWith("get") || call.name.startsWith("set"));
	}

	/** @param original what the code would call without added fields. It stays in charge of all other fields */
	static MethodHandle link(String name, MethodHandle original) {
		if (name.equals(FIND)) return MethodHandles.catchException(original, NoSuchFieldException.class, SEARCH);
		if (FINDERS.contains(name)) {
			MethodHandle find = MethodHandles.insertArguments(FIND_ADDED, 0, name);
			return MethodHandles.catchException(original, NoSuchFieldException.class, find.asType(find.type().changeReturnType(original.type().returnType())));
		}
		MethodHandle access = name.startsWith("get") ? GET : SET;
		return MethodHandles.guardWithTest(IS_ADDED, access.asType(original.type()), original);
	}

	private static Field search(NoSuchFieldException problem, Class<?> owner, String name) throws NoSuchFieldException {
		Shape shape = Shape.of(owner);
		for (Slots slots : shape == null ? List.<Slots>of() : shape.slots) {
			if (slots.fields.stream().noneMatch(field -> field.name.equals(name))) continue;
			return STAND_INS.computeIfAbsent(slots, each -> standIn(owner, each)).getDeclaredField(name);
		}
		throw problem;
	}

	/** What a lookup would find if the field was a real one. */
	private static Object find(String finder, NoSuchFieldException problem, Lookup caller, Class<?> owner, String name, Class<?> type) throws ReflectiveOperationException {
		Shape shape = Shape.of(owner);
		for (Slots slots : shape == null ? List.<Slots>of() : shape.slots) {
			int index = slots.indexOf(name, type.descriptorString());
			if (index < 0 || slots.isStatic(index) != finder.startsWith("findStatic")) continue;
			List<Class<?>> object = slots.isStatic(index) ? List.of() : List.of(owner);
			if (finder.endsWith("Getter")) return slots.getter(index).asType(MethodType.methodType(type, object));
			if (finder.endsWith("Setter")) return slots.setter(index).asType(MethodType.methodType(void.class, object).appendParameterTypes(type));
			Object variable = slots.variable(index, owner, type);
			if (variable != null) return variable;
		}
		throw problem;
	}

	/** @return what this object has in a field of a mod, no matter when the mod came */
	static Object read(Object owner, String name) throws ReflectiveOperationException {
		for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
			Field field;
			try {
				field = type.getDeclaredField(name);
			} catch (NoSuchFieldException notReal) {
				try {
					field = search(notReal, type, name);
				} catch (NoSuchFieldException notHere) {
					continue;
				}
				return added(field, owner);
			}
			field.setAccessible(true);
			return field.get(owner);
		}
		throw new NoSuchFieldException(name);
	}

	/** The other way round of {@link #read}. */
	static void write(Object owner, String name, Object value) throws ReflectiveOperationException {
		for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
			try {
				Field field = type.getDeclaredField(name);
				field.setAccessible(true);
				field.set(owner, value);
				return;
			} catch (NoSuchFieldException notReal) {
				Field field;
				try {
					field = search(notReal, type, name);
				} catch (NoSuchFieldException notHere) {
					continue;
				}
				try {
					set(field, owner, value);
					return;
				} catch (RuntimeException | Error e) {
					throw e;
				} catch (Throwable e) {
					throw new IllegalStateException(e);
				}
			}
		}
		throw new NoSuchFieldException(name);
	}

	private static Object added(Field field, Object owner) {
		try {
			return get(field, owner);
		} catch (RuntimeException | Error e) {
			throw e;
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	private static boolean isAdded(Field field) {
		return ADDED.containsKey(field);
	}

	private static Object get(Field field, Object owner) throws Throwable {
		return ADDED.get(field).getter.invokeExact(owner);
	}

	private static void set(Field field, Object owner, Object value) throws Throwable {
		ADDED.get(field).setter.invokeExact(owner, value);
	}

	private static Class<?> standIn(Class<?> owner, Slots slots) {
		ClassNode node = new ClassNode();
		node.visit(Opcodes.V17, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, owner.getName().replace('.', '/') + "$livemods$fields", null, "java/lang/Object", null);
		for (FieldNode field : slots.fields) node.fields.add(new FieldNode(field.access, field.name, field.desc, field.signature, null));
		try {
			Class<?> type = MethodHandles.privateLookupIn(owner, SELF).defineHiddenClass(Reshaper.write(node), false).lookupClass();
			for (Field field : type.getDeclaredFields()) ADDED.put(field, access(slots, field));
			return type;
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Access access(Slots slots, Field field) {
		int index = slots.indexOf(field.getName(), field.getType().descriptorString());
		MethodHandle getter = slots.getter(index);
		MethodHandle setter = slots.setter(index);
		if (slots.isStatic(index)) {
			getter = MethodHandles.dropArguments(getter, 0, Object.class);
			setter = MethodHandles.dropArguments(setter, 0, Object.class);
		}
		// a small number also fits into a field for bigger ones
		return new Access(getter, setter.asType(setter.type().changeParameterType(1, field.getType())).asType(setter.type()));
	}
}
