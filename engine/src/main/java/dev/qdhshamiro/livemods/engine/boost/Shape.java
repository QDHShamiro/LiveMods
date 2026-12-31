package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * A loaded class of the game that mods joined later. Java lets a loaded class change what its methods do, but not which
 * members it has. So everything new lives next to it: methods in a hidden class with the same rights, fields in {@link Slots}.
 */
final class Shape {
	/** In front of the name of a method whose code had to move. */
	private static final String OWN = "livemods$own$";
	/** The method that prepares the added fields of an object. */
	static final String FIELDS = "livemods$fields";

	/** A method that was added. {@code desc} is what the mod sees, {@code movedDesc} takes the object first. */
	record Added(String name, String desc, String movedDesc, int access) {
		boolean isStatic() {
			return (access & Opcodes.ACC_STATIC) != 0;
		}

		/** Whether a child of the class may have its own version. */
		boolean isVirtual() {
			return (access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0;
		}
	}

	final Class<?> type;
	/** The code from before the first mod joined. */
	final byte[] original;
	/** The same without the links it may have got while it was loaded. */
	final byte[] unlinked;
	/** The members Java knows, without code. They never change. */
	final ClassNode loaded;
	/** The class as it would be if the mods had been there from the start, without what prepares added fields. */
	byte[] complete;
	/** By name and desc. */
	final Map<String, Added> methods = new HashMap<>();
	final List<Slots> slots = new ArrayList<>();
	/** Internal names of the interfaces it would implement by now. */
	final Set<String> interfaces = new HashSet<>();
	/** Name and desc of what those have. */
	final Set<String> duckMethods = new HashSet<>();
	/** Class names of the mixins that joined later. */
	final Set<String> late = new HashSet<>();
	/** What prepares the fields of those mods in a constructor. */
	final List<Rebuild.Prepared> prepared = new ArrayList<>();
	/** A method that something else than Mixin has changed, empty if there is none, null if nobody has checked yet. */
	String difference;
	/** By name and desc of a method what it needs of its mod and old objects may not have. */
	final Map<String, Lacking.Needs> lacking = new HashMap<>();
	/** For added methods that replace one of a parent: by name and desc, the internal name of the class that has it. */
	final Map<String, String> overrides = new HashMap<>();
	/** Methods of this class that a child got its own version of, by name and desc. The value is where their code is now. */
	final Map<String, Added> forwards = new HashMap<>();
	/** By name and desc of a method that stays closed, the classes of mods that have their own version of it. */
	final Map<String, Set<String>> replaced = new HashMap<>();
	/** The hidden class with the added methods. */
	volatile Lookup code;
	/** What it is made of. */
	byte[] hidden;
	/** The fields that it prepares, null if there are none. */
	Slots prepares;

	Shape(Class<?> type, byte[] original) {
		this(type, original, LateClasses.before(type.getName().replace('.', '/'), original));
	}

	private Shape(Class<?> type, byte[] original, byte[] unlinked) {
		this(type, original, unlinked, Reshaper.read(original, ClassReader.SKIP_CODE), unlinked);
	}

	private Shape(Class<?> type, byte[] original, byte[] unlinked, ClassNode loaded, byte[] complete) {
		this.type = type;
		this.original = original;
		this.unlinked = unlinked;
		this.loaded = loaded;
		this.complete = complete;
	}

	/** For the next mod. Its methods are collected again, because it may reach into those of the others. */
	Shape next() {
		Shape next = new Shape(type, original, unlinked, loaded, complete);
		next.slots.addAll(slots);
		next.interfaces.addAll(interfaces);
		next.duckMethods.addAll(duckMethods);
		next.late.addAll(late);
		next.prepared.addAll(prepared);
		next.difference = difference;
		next.lacking.putAll(lacking);
		next.forwards.putAll(forwards);
		forwards.values().forEach(own -> next.methods.put(own.name + own.desc, own));
		replaced.forEach((method, by) -> next.replaced.put(method, new HashSet<>(by)));
		return next;
	}

	/** @return null if no mod joined this class later */
	static Shape of(Class<?> type) {
		Shape shape = World.settled().shape(type.getName().replace('.', '/'));
		return shape != null && shape.type == type ? shape : null;
	}

	Added added(String name, String desc) {
		return methods.get(name + desc);
	}

	void add(String name, String desc, int access) {
		boolean isStatic = (access & Opcodes.ACC_STATIC) != 0;
		methods.put(name + desc, new Added(name, desc, isStatic ? desc : "(L" + loaded.name + ';' + desc.substring(1), access));
	}

	/**
	 * Java would never call what a mod gave to a child of this class. So the method has to look for it first, and its own
	 * code moves next to the class, where {@code super} still finds it.
	 */
	void forward(String name, String desc) {
		String key = name + desc;
		if (forwards.containsKey(key)) return;
		add(OWN + name, desc, Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC);
		forwards.put(key, added(OWN + name, desc));
	}

	/** Java does not call the version that the class {@code by} has, so the method has to. */
	void replaced(String name, String desc, String by) {
		forward(name, desc);
		replaced.computeIfAbsent(name + desc, key -> new HashSet<>()).add(by);
	}

	/** @return the fields one mod added, null if none of them has this one */
	Slots slotsWith(String name, String desc) {
		for (Slots some : slots) {
			if (some.indexOf(name, desc) >= 0) return some;
		}
		return null;
	}

	/** Java checks the hidden class. Nothing uses it yet, unless there was one with the same code. */
	void define() throws ReflectiveOperationException {
		Lookup next = MethodHandles.privateLookupIn(type, MethodHandles.lookup()).defineHiddenClass(hidden, false, Lookup.ClassOption.NESTMATE);
		next.ensureInitialized(next.lookupClass());
		if (prepares != null) prepares.setup(next.findStatic(next.lookupClass(), FIELDS, MethodType.methodType(void.class, type)));
		code = next;
		for (Added added : methods.values()) ModOwners.moved(type.getName(), added.name, added.desc, next.lookupClass().getName(), added.movedDesc);
	}

	MethodHandle find(Added method) throws ReflectiveOperationException {
		return code.findStatic(code.lookupClass(), method.name, MethodType.fromMethodDescriptorString(method.movedDesc, type.getClassLoader()));
	}
}
