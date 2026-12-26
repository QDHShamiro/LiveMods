package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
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

	static {
		try {
			VALUES = MethodHandles.lookup().findVirtual(Slots.class, "values", MethodType.methodType(Object[].class, Object.class));
			CREATED = MethodHandles.lookup().findVirtual(Slots.class, "created", MethodType.methodType(void.class, Object.class));
		} catch (ReflectiveOperationException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	private static final class Entry {
		final Object[] values;
		volatile boolean ready;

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

	/** @param hooks what fills these fields at the end of every constructor. Objects that are not new have missed it */
	void missed(List<LateObjects.Missed> hooks) {
		missed = hooks;
	}

	/** What a constructor calls at its start, with the object. */
	MethodHandle created() {
		return CREATED.bindTo(this);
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
		return onValues(index, MethodHandles.insertArguments(MethodHandles.arrayElementGetter(Object[].class), 1, index));
	}

	/** Writes the field. Takes the object, or nothing for a static field, and the value. */
	MethodHandle setter(int index) {
		return onValues(index, MethodHandles.insertArguments(MethodHandles.arrayElementSetter(Object[].class), 1, index));
	}

	private MethodHandle onValues(int index, MethodHandle access) {
		return isStatic(index) ? access.bindTo(statics) : MethodHandles.filterArguments(access, 0, VALUES.bindTo(this));
	}

	/** Objects that were there before the mod get their fields filled when somebody looks for the first time. */
	private Object[] values(Object owner) {
		Entry entry = objects.get(owner);
		if (entry == null) entry = fill(owner, missed);
		if (entry.ready) return entry.values;
		synchronized (entry) { // another thread is still at it, or this one asks while it fills them
			return entry.values;
		}
	}

	private void created(Object owner) {
		fill(owner, List.of());
	}

	/** Every object has its own lock, because nobody knows what the code of a mod waits for. */
	private Entry fill(Object owner, List<LateObjects.Missed> hooks) {
		Entry entry = new Entry(fresh.clone());
		synchronized (entry) {
			Entry other = objects.putIfAbsent(owner, entry);
			if (other != null) return other;
			try {
				if (setup != null) setup.invoke(owner);
				for (LateObjects.Missed hook : hooks) run(hook, owner);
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

	private void run(LateObjects.Missed hook, Object owner) {
		try {
			hook.run(owner);
		} catch (Throwable e) {
			if (failed.add(hook)) LOG.error("{} failed for an object that is older than its mod", hook.hook(), e);
		}
	}

	/** An object that nobody has looked at yet has nothing to hand on, its copy gets filled the same way. */
	void copy(Object from, Object to) {
		Entry entry = objects.get(from);
		if (entry == null) return;
		Entry copy = new Entry(entry.values.clone());
		copy.ready = true;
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
