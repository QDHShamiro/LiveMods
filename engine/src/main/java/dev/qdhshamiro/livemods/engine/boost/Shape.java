package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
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

/**
 * A loaded class of the game that mods joined later. Java lets a loaded class change what its methods do, but not which
 * members it has. So everything new lives next to it: methods in a hidden class with the same rights, fields in {@link Slots}.
 */
final class Shape {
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
	/** The members Java knows, without code. They never change. */
	final ClassNode loaded;
	/** The class as it would be if the mods had been there from the start, without what prepares added fields. */
	byte[] complete;
	/** By name and desc. */
	final Map<String, Added> methods = new HashMap<>();
	final List<Slots> slots = new ArrayList<>();
	/** Internal names of the interfaces it would implement by now. */
	final Set<String> interfaces = new HashSet<>();
	/** Class names of the mixins that joined later. */
	final Set<String> late = new HashSet<>();
	/** What prepares the fields of those mods in a constructor. */
	final List<Rebuild.Step> prepared = new ArrayList<>();
	/** A method that something else than Mixin has changed, empty if there is none, null if nobody has checked yet. */
	String difference;
	/** The hidden class with the added methods. */
	Lookup code;

	Shape(Class<?> type, byte[] original) {
		this(type, original, Reshaper.read(original, ClassReader.SKIP_CODE), original);
	}

	private Shape(Class<?> type, byte[] original, ClassNode loaded, byte[] complete) {
		this.type = type;
		this.original = original;
		this.loaded = loaded;
		this.complete = complete;
	}

	/** For the next mod. Its methods are collected again, because it may reach into those of the others. */
	Shape next() {
		Shape next = new Shape(type, original, loaded, complete);
		next.slots.addAll(slots);
		next.interfaces.addAll(interfaces);
		next.late.addAll(late);
		next.prepared.addAll(prepared);
		next.difference = difference;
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

	/** @return the fields one mod added, null if none of them has this one */
	Slots slotsWith(String name, String desc) {
		for (Slots some : slots) {
			if (some.indexOf(name, desc) >= 0) return some;
		}
		return null;
	}

	MethodHandle find(Added method) throws ReflectiveOperationException {
		return code.findStatic(code.lookupClass(), method.name, MethodType.fromMethodDescriptorString(method.movedDesc, type.getClassLoader()));
	}
}
