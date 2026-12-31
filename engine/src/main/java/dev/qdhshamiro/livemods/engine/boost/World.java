package dev.qdhshamiro.livemods.engine.boost;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;

/** Everything that mods added to loaded classes. A finished world never changes, the next mod starts with a copy. */
final class World {
	private static volatile World current = new World();
	private static volatile World upcoming = current;
	private static Thread announcer;

	private final Map<String, Shape> shapes = new HashMap<>();
	/** Name and desc of all added members, to rule out most code quickly. */
	private final Set<String> added = new HashSet<>();
	private final Set<String> ducks = new HashSet<>();
	/** Name and desc of their methods. Code can call one on any child of the class that got it. */
	private final Set<String> duckMethods = new HashSet<>();
	/** Members that a mod wants to use although Java does not know that. */
	private final Set<String> widened = new HashSet<>();
	private final Set<String> widenedNames = new HashSet<>();
	private boolean hasFields;

	static World current() {
		return current;
	}

	/** For code that is running. If a mod is about to join, other threads wait the short time until it has or has not. */
	static World settled() {
		World now = current;
		if (upcoming == now) return now;
		boolean interrupted = false;
		synchronized (World.class) {
			while (upcoming != current && announcer != Thread.currentThread()) {
				try {
					World.class.wait();
				} catch (InterruptedException e) {
					interrupted = true;
				}
			}
			now = current;
		}
		if (interrupted) Thread.currentThread().interrupt();
		return now;
	}

	/** What classes that get loaded now have to know. */
	static World upcoming() {
		return upcoming;
	}

	/** Classes that get loaded from now on are made for this world, even if it is not in use yet. */
	void announce() {
		synchronized (World.class) {
			announcer = Thread.currentThread();
			upcoming = this;
		}
	}

	/** From now on code finds what this world knows. */
	void use() {
		synchronized (World.class) {
			upcoming = this;
			current = this;
			World.class.notifyAll();
		}
		Links.refresh();
	}

	World copy() {
		World copy = new World();
		copy.shapes.putAll(shapes);
		copy.added.addAll(added);
		copy.ducks.addAll(ducks);
		copy.duckMethods.addAll(duckMethods);
		copy.widened.addAll(widened);
		copy.widenedNames.addAll(widenedNames);
		copy.hasFields = hasFields;
		return copy;
	}

	Shape shape(String name) {
		return shapes.get(name);
	}

	void put(Shape shape) {
		shapes.put(shape.loaded.name, shape);
		added.addAll(shape.methods.keySet());
		for (Slots slots : shape.slots) added.addAll(slots.names());
		ducks.addAll(shape.interfaces);
		duckMethods.addAll(shape.duckMethods);
		hasFields |= !shape.slots.isEmpty();
	}

	/** Whether any class got new fields. */
	boolean hasFields() {
		return hasFields;
	}

	/**
	 * Java cannot forget what it has compiled of a hidden class, so the same code goes into a new one.
	 *
	 * @param again gets the class whose calls have to find the new one
	 * @return false if this class is not in use, or from somebody else
	 */
	boolean renew(Class<?> hidden, Set<Class<?>> again) throws ReflectiveOperationException {
		int end = hidden.getName().indexOf(Reshaper.HIDDEN + '/');
		Shape shape = end < 0 ? null : shapes.get(hidden.getName().substring(0, end).replace('.', '/'));
		if (shape == null || shape.code.lookupClass() != hidden) return false;
		shape.define();
		again.add(shape.type);
		return true;
	}

	/** An interface that some objects have although Java does not know it. */
	boolean isDuck(String name) {
		return ducks.contains(name);
	}

	void widen(String owner, String name, String desc) {
		widened.add(owner + '.' + name + desc);
		widenedNames.add(name + desc);
	}

	/** @param owner the class the code names, the member can also be in one of its parents */
	Members.Found findWidened(Members members, String owner, String name, String desc) {
		if (!widenedNames.contains(name + desc)) return null;
		Members.Found found = members.find(owner, name, desc);
		return found != null && widened.contains(found.owner().name + '.' + name + desc) ? found : null;
	}

	/** @return the class that got this method or field, the owner itself or one of its parents, or null */
	Shape findAdded(Members members, String owner, String name, String desc, boolean method) {
		if (!added.contains(name + desc)) return null;
		for (String type = owner; type != null; type = members.parent(type)) {
			Shape shape = shapes.get(type);
			if (shape != null && (method ? shape.added(name, desc) != null : shape.slotsWith(name, desc) != null)) return shape;
			ClassNode node = members.raw(type);
			if (node == null || (method ? Members.method(node, name, desc) != null : Members.field(node, name, desc) != null)) return null;
		}
		return null;
	}

	/** @return where {@code super.name()} finds the code of a method that looks for added versions first, or null if there is no such thing */
	Shape findForwarding(Members members, String owner, String name, String desc) {
		Members.Found found = members.find(owner, name, desc);
		Shape shape = found == null ? null : shapes.get(found.owner().name);
		return shape != null && shape.forwards.containsKey(name + desc) ? shape : null;
	}

	/** @return the added interface that gives this class a method it does not declare anywhere, or null */
	String duckWith(Members members, String owner, String name, String desc) {
		if (ducks.isEmpty() || owner.startsWith("[")) return null;
		for (String type = owner; type != null; type = members.parent(type)) {
			ClassNode node = members.raw(type);
			if (node == null || Members.method(node, name, desc) != null) return null;
			Shape shape = shapes.get(type);
			if (shape == null) continue;
			for (String duck : shape.interfaces) {
				ClassNode found = members.raw(duck);
				if (found != null && Members.method(found, name, desc) != null) return duck;
			}
		}
		return duckOfInterface(members, owner, name, desc);
	}

	/** @return the interface with this constant, if a class of the game only has it because a mod gave it the interface, or null */
	String constantOf(Members members, String owner, String name, String desc) {
		if (ducks.isEmpty() || owner.startsWith("[") || members.find(owner, name, desc) != null) return null;
		for (String type = owner; type != null; type = members.parent(type)) {
			Shape shape = shapes.get(type);
			if (shape == null) continue;
			for (String duck : shape.interfaces) {
				Members.Found found = members.find(duck, name, desc);
				if (found != null) return found.owner().name;
			}
		}
		return null;
	}

	/** Mods also give interfaces to interfaces of the game, and every class and interface below has their methods. */
	private String duckOfInterface(Members members, String owner, String name, String desc) {
		String duck = null;
		Set<String> above = new LinkedHashSet<>();
		for (String type = owner; type != null; type = members.parent(type)) members.addAllInterfaces(type, above);
		for (String type : above) {
			ClassNode node = members.raw(type);
			if (node != null && Members.method(node, name, desc) != null) return null;
			Shape shape = shapes.get(type);
			if (shape == null || duck != null) continue;
			for (String each : shape.interfaces) {
				ClassNode found = members.raw(each);
				if (found != null && Members.method(found, name, desc) != null) duck = each;
			}
		}
		return duck;
	}

	/** Whether code that mentions these classes and members may have to be changed. */
	boolean concerns(Mentions mentions) {
		for (String type : mentions.types()) {
			if (ducks.contains(type) || shapes.containsKey(type)) return true;
		}
		if (!shapes.isEmpty() && MethodsByName.concerns(mentions)) return true;
		if (hasFields && FieldsByName.concerns(mentions) || !Collections.disjoint(mentions.members(), duckMethods)) return true;
		return !widenedNames.isEmpty() && !Collections.disjoint(mentions.members(), widenedNames);
	}
}
