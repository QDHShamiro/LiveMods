package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandleInfo;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.lang.invoke.MutableCallSite;
import java.lang.invoke.SwitchPoint;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.objectweb.asm.Opcodes;

/**
 * Connects code to things that Java cannot reach by itself, because they came while the game was running. The code that
 * LiveMods changes calls these methods, each place in the code only once. After that Java runs it like a normal call.
 */
public final class Links {
	private static final Lookup SELF = MethodHandles.lookup();
	/** In front of the name of an added method when it stands in for a method handle. */
	static final String ADDED = "\0livemods:";
	/** What the default method of an interface is called when it takes the object as an argument. */
	static final String DEFAULT = "livemods$default$";

	/** Lambdas in older versions of Java find their code by the name of its class, and nobody can find a hidden class that way. */
	static final boolean LAMBDAS_NEED_NAMES = Runtime.version().feature() < 25;

	private static final MethodHandle FIND_IMPLEMENTATION;
	private static final MethodHandle FIND_DIRECT;
	private static final MethodHandle IS_CLASS;
	private static final MethodHandle IMPLEMENTS;
	private static final MethodHandle CHOOSE;
	private static SwitchPoint current = new SwitchPoint();

	static {
		try {
			FIND_IMPLEMENTATION = SELF.findVirtual(Virtual.class, "find", MethodType.methodType(MethodHandle.class, Object.class));
			FIND_DIRECT = SELF.findVirtual(Direct.class, "find", MethodType.methodType(MethodHandle.class));
			IS_CLASS = SELF.findStatic(Links.class, "isClass", MethodType.methodType(boolean.class, Class.class, Object.class));
			IMPLEMENTS = SELF.findVirtual(Implements.class, "test", MethodType.methodType(boolean.class, Object.class));
			CHOOSE = SELF.findStatic(Links.class, "choose", MethodType.methodType(int.class, MethodHandle.class, Map.class, Object.class, int.class));
		} catch (ReflectiveOperationException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	private Links() {
	}

	/** Calls that already found their target have to look again, because a class got more members. */
	static synchronized void refresh() {
		SwitchPoint old = current;
		current = new SwitchPoint();
		SwitchPoint.invalidateAll(new SwitchPoint[] {old});
	}

	private static synchronized SwitchPoint current() {
		return current;
	}

	/** A method that a mod added to a loaded class. */
	public static CallSite method(Lookup caller, String name, MethodType type, String owner, String desc, int opcode) throws ReflectiveOperationException {
		Class<?> target = load(caller, owner);
		Shape.Added added = added(target, name, desc);
		if (added.isVirtual() && opcode != Opcodes.INVOKESPECIAL) return new Virtual(caller, target, name, type, desc);
		return new Direct(target, name, type, desc);
	}

	private static Shape.Added added(Class<?> owner, String name, String desc) {
		Shape shape = Shape.of(owner);
		Shape.Added added = shape == null ? null : shape.added(name, desc);
		if (added == null) throw new NoSuchMethodError(owner.getName() + '.' + name + desc);
		return added;
	}

	/** A field that a mod added to a loaded class. */
	public static CallSite field(Lookup caller, String name, MethodType type, String owner, String desc, int opcode) throws ReflectiveOperationException {
		Shape shape = shape(caller, owner);
		Slots slots = shape == null ? null : shape.slotsWith(name, desc);
		if (slots == null) throw new NoSuchFieldError(owner + '.' + name + ' ' + desc);
		int index = slots.indexOf(name, desc);
		boolean read = opcode == Opcodes.GETFIELD || opcode == Opcodes.GETSTATIC;
		return new ConstantCallSite((read ? slots.getter(index) : slots.setter(index)).asType(type));
	}

	/** A call with which mods look up a field or a method by its name, or use what they have found. */
	public static CallSite byName(Lookup caller, String name, MethodType type) throws ReflectiveOperationException {
		MethodHandle original = caller.findVirtual(type.parameterType(0), name, type.dropParameterTypes(0, 1));
		return new ConstantCallSite(name.equals(MethodsByName.FIND) ? MethodsByName.link(original) : FieldsByName.link(name, original));
	}

	/**
	 * The start of a constructor. An object that has not been here is older than the mod.
	 *
	 * @param field name and desc of one of the fields that the mod has added
	 */
	public static CallSite created(Lookup caller, String name, MethodType type, String owner, String field) throws ReflectiveOperationException {
		Shape shape = shape(caller, owner);
		for (Slots slots : shape == null ? List.<Slots>of() : shape.slots) {
			if (slots.names().contains(field)) return new ConstantCallSite(slots.created().asType(type));
		}
		throw new NoSuchFieldError(owner + '.' + field);
	}

	/**
	 * Asks whether an object is older than the mod and has nothing in one of the fields that the mod fills in a constructor.
	 *
	 * @param name   one from {@link Lacking}
	 * @param fields name and desc of each
	 */
	public static CallSite lacks(Lookup caller, String name, MethodType type, String owner, String... fields) throws ReflectiveOperationException {
		Shape shape = shape(caller, owner);
		for (Slots slots : shape == null ? List.<Slots>of() : shape.slots) {
			if (slots.names().contains(fields[0])) return new ConstantCallSite(slots.lacks(List.of(fields), name.equals(Lacking.BROKEN)).asType(type));
		}
		throw new NoSuchFieldError(owner + '.' + fields[0]);
	}

	/**
	 * A member of a loaded class that is not public. With the mod there from the start it would be, or the code would sit
	 * in the class itself.
	 *
	 * @param from the class that is allowed to use the member, usually the owner
	 */
	public static CallSite member(Lookup caller, String name, MethodType type, String owner, String desc, int opcode, String from) throws ReflectiveOperationException {
		Class<?> target = load(caller, owner);
		Class<?> user = load(caller, from);
		if (opcode == Opcodes.GETSTATIC || opcode == Opcodes.GETFIELD) Finals.reads(caller.lookupClass(), target, name, desc);
		MethodType wanted = desc.startsWith("(") ? methodType(desc, target) : null;
		ReflectiveOperationException problem;
		try {
			return new ConstantCallSite(find(MethodHandles.privateLookupIn(user, SELF), target, name, type, wanted, opcode).asType(type));
		} catch (ReflectiveOperationException e) {
			problem = e;
		}
		if (opcode == Opcodes.INVOKESPECIAL && target.isInterface() && user != target) return member(caller, name, type, owner, desc, opcode, owner);
		if (opcode != Opcodes.NEW && opcode != Opcodes.INVOKESPECIAL) {
			for (Class<?> parent = target; parent != null; parent = parent.getSuperclass()) {
				try {
					return new ConstantCallSite(find(MethodHandles.privateLookupIn(parent, SELF), parent, name, type, wanted, opcode).asType(type));
				} catch (ReflectiveOperationException next) {
					problem.addSuppressed(next);
				}
			}
		}
		throw problem;
	}

	private static MethodHandle find(Lookup in, Class<?> owner, String name, MethodType type, MethodType wanted, int opcode) throws ReflectiveOperationException {
		return switch (opcode) {
			case Opcodes.GETFIELD -> in.findGetter(owner, name, type.returnType());
			case Opcodes.GETSTATIC -> in.findStaticGetter(owner, name, type.returnType());
			case Opcodes.PUTFIELD -> findSetter(in, owner, name, type.parameterType(1));
			case Opcodes.PUTSTATIC -> findStaticSetter(in, owner, name, type.parameterType(0));
			case Opcodes.INVOKESTATIC -> in.findStatic(owner, name, wanted);
			case Opcodes.INVOKESPECIAL -> in.findSpecial(owner, name, wanted, in.lookupClass());
			case Opcodes.NEW -> in.findConstructor(owner, wanted);
			default -> in.findVirtual(owner, name, wanted);
		};
	}

	/** Mods may write into fields that do not change in the normal game. */
	private static MethodHandle findSetter(Lookup in, Class<?> owner, String name, Class<?> type) throws ReflectiveOperationException {
		try {
			return in.findSetter(owner, name, type);
		} catch (IllegalAccessException isFinal) {
			if (owner.isRecord() && Finals.isReady()) return Finals.setter(owner, name, type, false);
			Field field = owner.getDeclaredField(name);
			field.setAccessible(true);
			return in.unreflectSetter(field);
		}
	}

	private static MethodHandle findStaticSetter(Lookup in, Class<?> owner, String name, Class<?> type) throws ReflectiveOperationException {
		try {
			return in.findStaticSetter(owner, name, type);
		} catch (IllegalAccessException isFinal) {
			if (!Finals.isReady()) throw isFinal;
			return Finals.setter(owner.getDeclaredField(name).getDeclaringClass(), name, type, true);
		}
	}

	/** Where a statement from the start of a class writes its static field, when it runs once more. */
	public static CallSite again(Lookup caller, String name, MethodType type, String owner) throws ReflectiveOperationException {
		return new ConstantCallSite(Finals.again(load(caller, owner), name, type.parameterType(0)));
	}

	/** A lambda or something similar whose code is an added method. */
	public static CallSite rebind(Lookup caller, String name, MethodType type, MethodHandle bootstrap, String owner, Object... arguments) throws Throwable {
		Shape shape = shape(caller, owner);
		if (shape == null) throw new NoSuchMethodError(owner);
		Object[] all = new Object[arguments.length + 3];
		all[0] = shape.code;
		all[1] = name;
		all[2] = type;
		for (int i = 0; i < arguments.length; i++) {
			if (arguments[i] instanceof String text && text.startsWith(ADDED)) {
				int split = text.indexOf('(');
				Shape.Added added = shape.added(text.substring(ADDED.length(), split), text.substring(split));
				if (added == null) throw new NoSuchMethodError(owner + '.' + text.substring(ADDED.length()));
				all[i + 3] = shape.find(added);
			} else {
				all[i + 3] = arguments[i];
			}
		}
		return LAMBDAS_NEED_NAMES && isLambda(bootstrap) ? lambda(bootstrap, all) : (CallSite) bootstrap.invokeWithArguments(all);
	}

	/** A lambda in an added method, whose code is another added method. */
	public static CallSite lambda(Lookup caller, String name, MethodType type, MethodHandle bootstrap, Object... arguments) throws Throwable {
		return lambda(bootstrap, Stream.concat(Stream.of(caller, name, type), Arrays.stream(arguments)).toArray());
	}

	private static boolean isLambda(MethodHandle bootstrap) {
		return MethodHandles.publicLookup().revealDirect(bootstrap).getDeclaringClass() == LambdaMetafactory.class;
	}

	/** The lambda calls a method handle that it holds, instead of a method by its name. */
	private static CallSite lambda(MethodHandle bootstrap, Object[] all) throws Throwable {
		MethodType type = (MethodType) all[2];
		MethodHandle code = (MethodHandle) all[4];
		all[2] = type.insertParameterTypes(0, MethodHandle.class);
		all[4] = MethodHandles.exactInvoker(code.type());
		MethodHandle maker = ((CallSite) bootstrap.invokeWithArguments(all)).getTarget().bindTo(code);
		// a lambda that holds nothing is always the same object
		return new ConstantCallSite(type.parameterCount() > 0 ? maker : MethodHandles.constant(type.returnType(), maker.invoke()));
	}

	/** A method of an interface that a mod gave to a class of the game. */
	public static CallSite duck(Lookup caller, String name, MethodType type, String owner, String desc) throws ReflectiveOperationException {
		return new Virtual(caller, load(caller, owner), name, type, desc);
	}

	/** The start of a method that children got their own version of. Runs that one if the object has it, otherwise the old code. */
	public static CallSite forward(Lookup caller, String name, MethodType type, String owner, String desc) throws ReflectiveOperationException {
		return new Forward(caller, load(caller, owner), name, type, desc);
	}

	/** Whether an object would be an instance of this interface if the mod had been there from the start. */
	public static CallSite isDuck(Lookup caller, String name, MethodType type, String owner) throws ReflectiveOperationException {
		return new ConstantCallSite(IMPLEMENTS.bindTo(new Implements(load(caller, owner))).asType(type));
	}

	/** What {@link Class#isAssignableFrom} would say if the mod had been there from the start. */
	public static boolean isAbove(Class<?> parent, Class<?> child) {
		if (parent.isAssignableFrom(child)) return true;
		return parent.isInterface() && !child.isPrimitive() && !child.isArray() && new Implements(parent).has(child);
	}

	/** What {@link Class#isInstance} would say if the mod had been there from the start. */
	public static boolean isInstance(Class<?> type, Object thing) {
		return thing != null && isAbove(type, thing.getClass());
	}

	/** What {@link Class#cast} would do if the mod had been there from the start. */
	public static Object cast(Class<?> type, Object thing) {
		return thing == null || isAbove(type, thing.getClass()) ? thing : type.cast(thing);
	}

	/** A switch over the class of an object, where some of the interfaces it asks for are added ones. */
	public static CallSite typeSwitch(Lookup caller, String name, MethodType type, MethodHandle bootstrap, String ducks, Object... labels) throws Throwable {
		Object[] all = Stream.concat(Stream.of(caller, name, type), Arrays.stream(labels)).toArray();
		MethodHandle plain = ((CallSite) bootstrap.invokeWithArguments(all)).dynamicInvoker();
		Map<Integer, Implements> cases = new TreeMap<>();
		for (String duck : ducks.split(",")) {
			String[] parts = duck.split(" ");
			cases.put(Integer.parseInt(parts[0]), new Implements(load(caller, parts[1])));
		}
		MethodHandle chosen = MethodHandles.insertArguments(CHOOSE, 0, plain.asType(MethodType.methodType(int.class, Object.class, int.class)), cases);
		return new ConstantCallSite(chosen.asType(type));
	}

	/**
	 * @param cases the added interfaces by their place in the switch, first ones first
	 * @return the place of the first case from {@code from} on that fits
	 */
	private static int choose(MethodHandle plain, Map<Integer, Implements> cases, Object thing, int from) throws Throwable {
		int found = (int) plain.invokeExact(thing, from);
		for (Map.Entry<Integer, Implements> each : cases.entrySet()) {
			if (each.getKey() >= from && each.getKey() < found && each.getValue().test(thing)) return each.getKey();
		}
		return found;
	}

	private static boolean isClass(Class<?> expected, Object thing) {
		return thing != null && thing.getClass() == expected;
	}

	private static Shape shape(Lookup caller, String owner) throws ClassNotFoundException {
		return Shape.of(load(caller, owner));
	}

	private static Class<?> load(Lookup caller, String name) throws ClassNotFoundException {
		return Class.forName(name.replace('/', '.'), false, caller.lookupClass().getClassLoader());
	}

	private static MethodType methodType(String desc, Class<?> near) {
		return MethodType.fromMethodDescriptorString(desc, near.getClassLoader() == null ? Links.class.getClassLoader() : near.getClassLoader());
	}

	/** The class itself, its parents and everything they implement, closest first. */
	private static Set<Class<?>> family(Class<?> type) {
		Set<Class<?>> all = new LinkedHashSet<>();
		for (Class<?> parent = type; parent != null; parent = parent.getSuperclass()) all.add(parent);
		for (Class<?> parent : List.copyOf(all)) addInterfaces(parent, all);
		return all;
	}

	private static void addInterfaces(Class<?> type, Set<Class<?>> all) {
		for (Class<?> parent : type.getInterfaces()) {
			if (all.add(parent)) addInterfaces(parent, all);
		}
	}

	private static final class Implements {
		private final Class<?> duck;
		private volatile Known known;

		/** Many threads ask at the same time, so both change at once. */
		private record Known(SwitchPoint valid, ClassValue<Boolean> types) {
		}

		Implements(Class<?> duck) {
			this.duck = duck;
		}

		boolean test(Object thing) {
			if (thing == null || duck.isInstance(thing)) return thing != null;
			Known now = known;
			if (now == null || now.valid().hasBeenInvalidated()) {
				known = now = new Known(current(), new ClassValue<>() {
					@Override
					protected Boolean computeValue(Class<?> type) {
						return has(type);
					}
				});
			}
			return now.types().get(thing.getClass());
		}

		boolean has(Class<?> type) {
			return family(type).stream().map(Shape::of).anyMatch(shape -> shape != null && shape.interfaces.contains(duck.getName().replace('.', '/')));
		}
	}

	/** Always the same method, until the next mod joins. */
	private static final class Direct extends MutableCallSite {
		private final Class<?> owner;
		private final String name;
		private final String desc;
		private final MethodHandle search;
		private MethodHandle last;

		Direct(Class<?> owner, String name, MethodType type, String desc) throws ReflectiveOperationException {
			super(type);
			this.owner = owner;
			this.name = name;
			this.desc = desc;
			search = MethodHandles.foldArguments(MethodHandles.exactInvoker(type), FIND_DIRECT.bindTo(this));
			find();
		}

		private synchronized MethodHandle find() throws ReflectiveOperationException {
			SwitchPoint valid = current();
			Shape shape = Shape.of(owner);
			// old code that is still running may need something that Mixin calls by another name now
			boolean outdated = last != null && shape != null && shape.added(name, desc) == null;
			if (!outdated) last = Shape.of(owner).find(added(owner, name, desc)).asType(type());
			setTarget(valid.guardWithTest(last, search));
			return last;
		}
	}

	/** Depends on the object. Remembers the class it saw first, which is the only one at most places. */
	private static class Virtual extends MutableCallSite {
		private final Lookup caller;
		final Class<?> owner;
		final String name;
		final String desc;
		private final MethodHandle search;
		private boolean seenOne;
		private ClassValue<MethodHandle> known;
		private SwitchPoint valid;

		Virtual(Lookup caller, Class<?> owner, String name, MethodType type, String desc) {
			super(type);
			this.caller = caller;
			this.owner = owner;
			this.name = name;
			this.desc = desc;
			MethodHandle find = FIND_IMPLEMENTATION.bindTo(this).asType(MethodType.methodType(MethodHandle.class, type.parameterType(0)));
			search = MethodHandles.foldArguments(MethodHandles.exactInvoker(type), find);
			setTarget(search);
		}

		private synchronized MethodHandle find(Object thing) {
			if (thing == null) throw new NullPointerException("Cannot call " + owner.getName() + '.' + name + "() because the object is null");
			if (valid == null || valid.hasBeenInvalidated()) {
				valid = current();
				seenOne = false;
				known = new ClassValue<>() {
					@Override
					protected MethodHandle computeValue(Class<?> type) {
						try {
							return implementation(type).asType(type());
						} catch (ReflectiveOperationException e) {
							throw (Error) new IncompatibleClassChangeError(type.getName() + " has no " + owner.getName() + '.' + name + desc).initCause(e);
						}
					}
				};
			}
			MethodHandle found = known.get(thing.getClass());
			if (!seenOne) {
				seenOne = true;
				MethodHandle isClass = IS_CLASS.bindTo(thing.getClass()).asType(MethodType.methodType(boolean.class, type().parameterType(0)));
				setTarget(valid.guardWithTest(MethodHandles.guardWithTest(isClass, found, search), search));
			}
			return found;
		}

		/** The closest parent wins, no matter whether it had the method all along or got it from a mod. */
		MethodHandle implementation(Class<?> type) throws ReflectiveOperationException {
			MethodType plain = methodType(desc, owner);
			// Java finds these in an interface too, and no class has its own getClass
			if (owner.isInterface() && isOfEveryObject(name, plain)) return caller.findVirtual(Object.class, name, plain);
			for (Class<?> parent = type; parent != null; parent = parent.getSuperclass()) {
				Shape shape = Shape.of(parent);
				Shape.Added added = shape == null ? null : shape.added(name, desc);
				if (added != null && added.isVirtual()) return shape.find(added);
				MethodHandle own = declared(parent, name, plain);
				if (own != null) return own;
			}
			if (owner.isAssignableFrom(type)) {
				MethodHandle found = fromInterface(type, plain);
				return found == null ? caller.findVirtual(owner, name, plain) : found;
			}
			MethodHandle found = defaultFor(type, plain.insertParameterTypes(0, Object.class));
			if (found == null) throw new NoSuchMethodException(owner.getName() + '.' + name + desc);
			return found;
		}

		private static boolean isOfEveryObject(String name, MethodType plain) {
			try {
				Object.class.getMethod(name, plain.parameterArray());
				return true;
			} catch (NoSuchMethodException e) {
				return false;
			}
		}

		static MethodHandle declared(Class<?> parent, String name, MethodType plain) {
			try {
				Lookup in = MethodHandles.privateLookupIn(parent, SELF);
				MethodHandle found = in.findVirtual(parent, name, plain);
				MethodHandleInfo info = in.revealDirect(found);
				return info.getDeclaringClass() == parent && !Modifier.isPrivate(info.getModifiers()) ? found : null;
			} catch (ReflectiveOperationException e) {
				return null;
			}
		}

		/** Mods also add methods to interfaces of the game. One that builds on another has the last word. */
		private MethodHandle fromInterface(Class<?> type, MethodType plain) throws ReflectiveOperationException {
			Class<?> best = null;
			MethodHandle found = null;
			for (Class<?> each : family(type)) {
				if (!each.isInterface() || best != null && !best.isAssignableFrom(each)) continue;
				Shape shape = Shape.of(each);
				Shape.Added added = shape == null ? null : shape.added(name, desc);
				MethodHandle own = added != null && added.isVirtual() ? shape.find(added) : declared(each, name, plain);
				if (own == null) continue;
				best = each;
				found = own;
			}
			return found;
		}

		/** @return the default method of the most precise interface that mods gave to this class or to an interface it has, or null */
		private MethodHandle defaultFor(Class<?> type, MethodType wanted) throws ReflectiveOperationException {
			Class<?> best = null;
			MethodHandle found = null;
			for (Class<?> parent : family(type)) {
				Shape shape = Shape.of(parent);
				if (shape == null) continue;
				for (String each : shape.interfaces) {
					Class<?> duck = Class.forName(each.replace('/', '.'), false, parent.getClassLoader());
					if (best != null && !best.isAssignableFrom(duck)) continue;
					// a loaded interface has them next to it
					Shape own = Shape.of(duck);
					Shape.Added added = own == null ? null : own.added(DEFAULT + name, wanted.toMethodDescriptorString());
					try {
						found = added != null ? own.find(added) : MethodHandles.privateLookupIn(duck, SELF).findStatic(duck, DEFAULT + name, wanted);
						best = duck;
					} catch (NoSuchMethodException | IllegalAccessException notHere) {
						// one of the others
					}
				}
			}
			return found;
		}
	}

	/** For code that Java has already sent to the right parent, only without knowing what mods added in between. */
	private static final class Forward extends Virtual {
		Forward(Lookup caller, Class<?> owner, String name, MethodType type, String desc) {
			super(caller, owner, name, type, desc);
		}

		@Override
		MethodHandle implementation(Class<?> type) throws ReflectiveOperationException {
			MethodType plain = methodType(desc, owner);
			Shape own = Shape.of(owner);
			Set<String> replacing = own.replaced.getOrDefault(name + desc, Set.of());
			Shape closest = null;
			for (Class<?> parent = type; parent != null && parent != owner; parent = parent.getSuperclass()) {
				// Java would not call it, but it was written in place of this method
				if (replacing.contains(parent.getName().replace('.', '/'))) return MethodHandles.privateLookupIn(parent, SELF).findVirtual(parent, name, plain);
				Shape shape = Shape.of(parent);
				if (shape != null && shape.overrides.containsKey(name + desc)) {
					if (closest == null) closest = shape;
				} else if (declared(parent, name, plain) != null) {
					closest = null; // this one has just called its parent
				}
			}
			if (closest != null && owner.getName().replace('.', '/').equals(closest.overrides.get(name + desc))) return closest.find(closest.added(name, desc));
			return own.find(own.forwards.get(name + desc));
		}
	}
}
