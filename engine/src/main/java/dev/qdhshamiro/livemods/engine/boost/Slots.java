package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.FieldNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.util.WeakIdentityMap;

/** The fields one mod adds to a class. A loaded class cannot get new fields, so they are kept next to its objects. */
final class Slots {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final MethodHandle VALUES;
	private static final MethodHandle CREATED;
	private static final MethodHandle LACKS;
	private static final MethodHandle STATIC;
	/** Java 17 does not have these yet. */
	private static final Method COORDINATES = combiner("insertCoordinates", VarHandle.class, int.class, Object[].class);
	private static final Method FILTER = combiner("filterCoordinates", VarHandle.class, int.class, MethodHandle[].class);
	private static final Method VALUE = combiner("filterValue", VarHandle.class, MethodHandle.class, MethodHandle.class);

	static {
		try {
			VALUES = MethodHandles.lookup().findVirtual(Slots.class, "values", MethodType.methodType(Object[].class, Object.class));
			CREATED = MethodHandles.lookup().findVirtual(Slots.class, "created", MethodType.methodType(void.class, Object.class));
			STATIC = MethodHandles.lookup().findVirtual(Slots.class, "readStatic", MethodType.methodType(Object.class, int.class));
			LACKS = MethodHandles.lookup().findVirtual(Slots.class, "lacks", MethodType.methodType(boolean.class, int[].class, boolean.class, Object.class));
		} catch (ReflectiveOperationException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	private static final class Entry {
		final Object[] values;
		volatile boolean ready;
		/** Whether the object is from before the mod. */
		volatile boolean isOld;
		/** Whether a hook that should fill the fields of an old object has failed. */
		volatile boolean isBroken;

		Entry(Object[] values) {
			this.values = values;
		}
	}

	final List<FieldNode> fields;
	private final Object[] fresh;
	private final Object[] statics;
	private final WeakIdentityMap<Entry> objects = new WeakIdentityMap<>();
	private final Set<LateObjects.Missed> failed = ConcurrentHashMap.newKeySet();
	/** Whether the constructors have to tell which objects are new. */
	final boolean knowsNew;
	private MethodHandle setup;
	private List<LateObjects.Missed> missed = List.of();
	/** The class whose constructors also fill static fields, as long as nobody has looked for those in vain. */
	private volatile Class<?> creates;

	Slots(List<FieldNode> fields, boolean knowsNew) {
		this.fields = fields;
		this.knowsNew = knowsNew;
		fresh = fields.stream().map(Slots::initial).toArray();
		statics = fresh.clone();
	}

	/** @param setup what the constructor of the mod's class does with these fields, takes the object */
	void setup(MethodHandle setup) {
		this.setup = setup;
	}

	/**
	 * @param hooks   what fills these fields at the end of every constructor. Objects that are not new have missed it
	 * @param creates the class of the objects if that also fills static fields, or null
	 */
	void missed(List<LateObjects.Missed> hooks, Class<?> creates) {
		missed = hooks;
		this.creates = creates;
	}

	/** What a constructor calls at its start, with the object. */
	MethodHandle created() {
		return CREATED.bindTo(this);
	}

	/**
	 * @param wanted name and desc of some of these fields
	 * @param broken whether to ask only about objects for which a hook has failed
	 * @return takes an object and tells whether it is from before the mod and one of the fields still has nothing in it
	 */
	MethodHandle lacks(List<String> wanted, boolean broken) {
		List<String> names = names();
		return MethodHandles.insertArguments(LACKS, 0, this, wanted.stream().mapToInt(names::indexOf).toArray(), broken);
	}

	private boolean lacks(int[] wanted, boolean broken, Object owner) {
		Entry entry = entry(owner);
		if (!(broken ? entry.isBroken : entry.isOld)) return false;
		for (int index : wanted) {
			if (Objects.equals(entry.values[index], fresh[index])) return true;
		}
		return false;
	}

	/** Name and desc of each field. */
	List<String> names() {
		return fields.stream().map(field -> field.name + field.desc).toList();
	}

	int indexOf(String name, String desc) {
		for (int i = 0; i < fields.size(); i++) {
			if (fields.get(i).name.equals(name) && fields.get(i).desc.equals(desc)) return i;
		}
		return -1;
	}

	boolean isStatic(int index) {
		return (fields.get(index).access & Opcodes.ACC_STATIC) != 0;
	}

	/** Reads the field. Takes the object, or nothing for a static field. */
	MethodHandle getter(int index) {
		if (isStatic(index) && creates != null) return MethodHandles.insertArguments(STATIC, 0, this, index);
		return onValues(index, MethodHandles.insertArguments(MethodHandles.arrayElementGetter(Object[].class), 1, index));
	}

	/** A static method can ask before anybody has looked at an old object. Then an empty one goes through what the constructors do. */
	private Object readStatic(int index) {
		if (statics[index] == null && creates != null) fillStatics();
		return statics[index];
	}

	private synchronized void fillStatics() {
		Class<?> type = creates;
		if (type == null) return;
		creates = null;
		try {
			entry(Copies.empty(type));
		} catch (ReflectiveOperationException | RuntimeException e) {
			LOG.warn("The static fields for {} stay empty until there is a new one", type.getName(), e);
		}
	}

	/** Writes the field. Takes the object, or nothing for a static field, and the value. */
	MethodHandle setter(int index) {
		return onValues(index, MethodHandles.insertArguments(MethodHandles.arrayElementSetter(Object[].class), 1, index));
	}

	/**
	 * Like the one Java makes for a real field.
	 *
	 * @param owner the class of the objects
	 * @return null if this Java or this kind of field cannot do that
	 */
	VarHandle variable(int index, Class<?> owner, Class<?> type) throws ReflectiveOperationException {
		// it compares boxes, and only of these there is one for each value
		if (COORDINATES == null || type.isPrimitive() && type != boolean.class && type != byte.class) return null;
		VarHandle variable = MethodHandles.arrayElementVarHandle(Object[].class);
		if (isStatic(index)) {
			variable = (VarHandle) COORDINATES.invoke(null, variable, 0, new Object[] {statics, index});
		} else {
			MethodHandle values = VALUES.bindTo(this).asType(MethodType.methodType(Object[].class, owner));
			variable = (VarHandle) COORDINATES.invoke(null, variable, 1, new Object[] {index});
			variable = (VarHandle) FILTER.invoke(null, variable, 0, new MethodHandle[] {values});
		}
		MethodHandle same = MethodHandles.identity(Object.class);
		return (VarHandle) VALUE.invoke(null, variable, same.asType(MethodType.methodType(Object.class, type)), same.asType(MethodType.methodType(type, Object.class)));
	}

	private static Method combiner(String name, Class<?>... types) {
		try {
			return MethodHandles.class.getMethod(name, types);
		} catch (NoSuchMethodException e) {
			return null;
		}
	}

	private MethodHandle onValues(int index, MethodHandle access) {
		return isStatic(index) ? access.bindTo(statics) : MethodHandles.filterArguments(access, 0, VALUES.bindTo(this));
	}

	/** Objects that were there before the mod get their fields filled when somebody looks for the first time. */
	private Object[] values(Object owner) {
		return entry(owner).values;
	}

	private Entry entry(Object owner) {
		Entry entry = objects.get(owner);
		if (entry == null) entry = fill(owner, missed, true);
		if (entry.ready) return entry;
		synchronized (entry) { // another thread is still at it, or this one asks while it fills them
			return entry;
		}
	}

	private void created(Object owner) {
		fill(owner, List.of(), false).isOld = false; // the constructor of a parent may have asked for a field already
	}

	/** Every object has its own lock, because nobody knows what the code of a mod waits for. */
	private Entry fill(Object owner, List<LateObjects.Missed> hooks, boolean isOld) {
		Entry entry = new Entry(fresh.clone());
		entry.isOld = isOld;
		synchronized (entry) {
			Entry other = objects.putIfAbsent(owner, entry);
			if (other != null) return other;
			try {
				if (setup != null) setup.invoke(owner);
				for (LateObjects.Missed hook : hooks) entry.isBroken |= !run(hook, owner);
			} catch (RuntimeException | Error e) {
				throw e;
			} catch (Throwable e) {
				throw new IllegalStateException(e);
			} finally {
				entry.ready = true;
			}
			return entry;
		}
	}

	private boolean run(LateObjects.Missed hook, Object owner) {
		try {
			hook.run(owner);
			return true;
		} catch (Throwable e) {
			if (failed.add(hook)) LOG.error("{} failed for an object that is older than its mod", hook.hook(), e);
			return false;
		}
	}

	/** An object that nobody has looked at yet has nothing to hand on, its copy gets filled the same way. */
	void copy(Object from, Object to) {
		Entry entry = objects.get(from);
		if (entry == null) return;
		Entry copy = new Entry(entry.values.clone());
		copy.ready = true;
		copy.isOld = entry.isOld;
		copy.isBroken = entry.isBroken;
		synchronized (this) {
			objects.put(to, copy);
		}
	}

	private static Object initial(FieldNode field) {
		Object value = field.value;
		return switch (Type.getType(field.desc).getSort()) {
			case Type.BOOLEAN -> value instanceof Integer number && number != 0;
			case Type.CHAR -> (char) (value instanceof Integer number ? number : 0);
			case Type.BYTE -> (byte) (value instanceof Integer number ? number : 0);
			case Type.SHORT -> (short) (value instanceof Integer number ? number : 0);
			case Type.INT -> value == null ? (Object) 0 : value;
			case Type.LONG -> value == null ? (Object) 0L : value;
			case Type.FLOAT -> value == null ? (Object) 0F : value;
			case Type.DOUBLE -> value == null ? (Object) 0D : value;
			default -> value;
		};
	}
}
