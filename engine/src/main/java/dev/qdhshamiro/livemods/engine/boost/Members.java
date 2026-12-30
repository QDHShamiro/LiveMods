package dev.qdhshamiro.livemods.engine.boost;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import dev.qdhshamiro.livemods.engine.boot.OpenGame;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/**
 * What classes look like in their jar, before any mod, and with what LiveMods has opened. Mods only ever open members
 * up, so a member that is public here is public for sure. For all others {@link Links#member} finds a way.
 */
final class Members {
	private final Map<String, ClassNode> known = new HashMap<>();

	/** Where a member is declared. */
	record Found(ClassNode owner, int access) {
		boolean has(int flag) {
			return (access & flag) != 0;
		}
	}

	private static byte[] load(String name) {
		try {
			return FabricLauncherBase.getLauncher().getClassByteArray(name.replace('/', '.'), false);
		} catch (IOException e) {
			return null;
		}
	}

	static byte[] code(String name) throws NotLiveException {
		byte[] code = load(name);
		if (code == null) throw new NotLiveException(CodeChanger.shortName(name) + " is missing");
		return code;
	}

	/** @return the class without code, or null if there is none */
	ClassNode raw(String name) {
		if (known.containsKey(name)) return known.get(name);
		byte[] code = load(name);
		if (code != null && OpenGame.isOpen(name)) OpenGame.open(code);
		ClassNode node = code == null ? null : Reshaper.read(code, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		known.put(name, node);
		return node;
	}

	/** The class as Java knows it is better than the one from the jar. */
	void know(ClassNode loaded) {
		known.put(loaded.name, loaded);
	}

	String parent(String name) {
		ClassNode node = raw(name);
		return node == null ? null : node.superName;
	}

	/** Looks like Java does: the class, its parents, then the interfaces. */
	Found find(String owner, String name, String desc) {
		boolean method = desc.startsWith("(");
		for (ClassNode node = raw(owner); node != null; node = node.superName == null ? null : raw(node.superName)) {
			Found found = declared(node, name, desc, method);
			if (found != null) return found;
		}
		for (ClassNode node = raw(owner); node != null; node = node.superName == null ? null : raw(node.superName)) {
			Found found = inInterfaces(node, name, desc, method);
			if (found != null) return found;
		}
		return null;
	}

	private Found inInterfaces(ClassNode node, String name, String desc, boolean method) {
		for (String each : node.interfaces) {
			ClassNode type = raw(each);
			if (type == null) continue;
			Found found = declared(type, name, desc, method);
			if (found == null) found = inInterfaces(type, name, desc, method);
			if (found != null) return found;
		}
		return null;
	}

	private static Found declared(ClassNode node, String name, String desc, boolean method) {
		if (method) {
			MethodNode found = method(node, name, desc);
			return found == null ? null : new Found(node, found.access);
		}
		FieldNode found = field(node, name, desc);
		return found == null ? null : new Found(node, found.access);
	}

	static MethodNode method(ClassNode node, String name, String desc) {
		for (MethodNode method : node.methods) {
			if (method.name.equals(name) && method.desc.equals(desc)) return method;
		}
		return null;
	}

	static FieldNode field(ClassNode node, String name, String desc) {
		for (FieldNode field : node.fields) {
			if (field.name.equals(name) && field.desc.equals(desc)) return field;
		}
		return null;
	}

	boolean isParent(String parent, String of) {
		for (String type = of; type != null; type = parent(type)) {
			if (type.equals(parent)) return true;
		}
		return false;
	}

	/** @return all interfaces of a class and its parents that have this method, with or without code */
	Set<String> interfacesWith(String type, String name, String desc) {
		Set<String> found = new HashSet<>();
		for (ClassNode node = raw(type); node != null; node = node.superName == null ? null : raw(node.superName)) addInterfaces(node, name, desc, found);
		return found;
	}

	private void addInterfaces(ClassNode node, String name, String desc, Set<String> found) {
		for (String each : node.interfaces) {
			ClassNode type = raw(each);
			if (type == null) continue;
			if (method(type, name, desc) != null) found.add(each);
			addInterfaces(type, name, desc, found);
		}
	}

	/** Those that Java knows, without the ones of the parents of the class. */
	void addAllInterfaces(String type, Set<String> found) {
		ClassNode node = raw(type);
		if (node == null) return;
		for (String each : node.interfaces) {
			if (found.add(each)) addAllInterfaces(each, found);
		}
	}

	/** Whether the type or one of its parents has this interface already. */
	boolean isImplemented(String type, String wanted) {
		if (type == null) return false;
		if (type.equals(wanted)) return true;
		ClassNode node = raw(type);
		if (node == null) return false;
		return isImplemented(node.superName, wanted) || node.interfaces.stream().anyMatch(each -> isImplemented(each, wanted));
	}

	/**
	 * @param moved whether the code is in the hidden class next to {@code user} and not in it
	 * @return whether the code can use the member without help
	 */
	boolean reachable(ClassNode user, boolean moved, String owner, Found member) {
		ClassNode named = raw(owner);
		boolean near = samePackage(user.name, owner);
		if (named != null && !near && (named.access & Opcodes.ACC_PUBLIC) == 0) return false;
		if (member.has(Opcodes.ACC_PUBLIC)) return true;
		if (member.has(Opcodes.ACC_PRIVATE)) return nest(user).equals(nest(member.owner));
		if (samePackage(user.name, member.owner.name)) return true;
		return member.has(Opcodes.ACC_PROTECTED) && !moved && isParent(member.owner.name, user.name);
	}

	private static String nest(ClassNode node) {
		return node.nestHostClass == null ? node.name : node.nestHostClass;
	}

	private static boolean samePackage(String a, String b) {
		return a.substring(0, a.lastIndexOf('/') + 1).equals(b.substring(0, b.lastIndexOf('/') + 1));
	}
}
