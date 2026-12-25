package dev.qdhshamiro.livemods.engine.boost;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener;
import net.fabricmc.loader.impl.lib.classtweaker.api.ClassTweaker;
import net.fabricmc.loader.impl.lib.classtweaker.api.ClassTweakerReader;
import net.fabricmc.loader.impl.lib.classtweaker.utils.EntryTriple;

/**
 * What new mods open up with their access wideners and class tweakers. Classes that get loaded from now on get all of
 * it from the loader. For those that are loaded, closed members get links, and a mod that needs more has to wait.
 */
public final class LateTweaks {
	private static final int CLOSED = Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL;
	private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
	/** The loader knows what mods opened in these classes, but not whether that was in time. */
	private static final Set<String> LATE = new HashSet<>();

	private record File(byte[] text, String namespace) {
	}

	private record Member(String owner, String name, String desc) {
	}

	private final ClassTweaker wanted = ClassTweaker.newInstance();
	private final List<File> files = new ArrayList<>();
	private final Set<String> hidden = new HashSet<>();
	private final Set<String> closed = new HashSet<>();
	private final Set<Member> members = new HashSet<>();
	private final Set<Member> fixed = new HashSet<>();
	private final Map<String, Set<String>> interfaces = new HashMap<>();

	/** @param text the whole file */
	public void read(byte[] text, String namespace) throws NotLiveException {
		try {
			ClassTweakerReader.create(wanted).read(text, namespace);
		} catch (RuntimeException e) {
			throw new NotLiveException("Its access widener does not fit this version of the game", e);
		}
		files.add(new File(text, namespace));
	}

	/** Tells the loader about it and finds out for which classes that is too late. */
	void use(Members game) throws NotLiveException {
		if (files.isEmpty()) return;
		ClassTweaker real = FabricLoaderImpl.INSTANCE.getClassTweaker();
		for (String target : wanted.getTargets()) compare(game.raw(target), LATE.contains(target) ? null : real.getAccessWidener(target));
		LATE.addAll(wanted.getTargets());
		for (File file : files) ClassTweakerReader.create(real).read(file.text, file.namespace);

		// asked last, so a class that another thread loads meanwhile is either opened by the loader or counted here
		hidden.removeIf(type -> !isLoaded(type));
		closed.removeIf(type -> !isLoaded(type));
		members.removeIf(member -> !isLoaded(member.owner));
		fixed.removeIf(member -> !isLoaded(member.owner));
		for (String target : wanted.getTargets()) {
			if (!isLoaded(target)) continue;
			if (!wanted.getEnumExtensions(target).isEmpty()) throw new NotLiveException("It adds a value to " + CodeChanger.shortName(target) + ", which only works at the start");
			for (var added : wanted.getInjectedInterfaces(target)) {
				if (!game.isImplemented(target, added.getInterfaceName())) interfaces.computeIfAbsent(target, any -> new HashSet<>()).add(added.getInterfaceName());
			}
		}
	}

	private static boolean isLoaded(String type) {
		return FabricLauncherBase.getLauncher().isClassLoaded(type.replace('/', '.'));
	}

	/** @param before what other mods opened in time, or null */
	private void compare(ClassNode type, AccessWidener before) {
		if (type == null) return;
		AccessWidener after = wanted.getAccessWidener(type.name);
		if (after == null) return;
		int typeAccess = before == null ? type.access : before.getClassAccess().apply(type.access, type.name, type.access);
		int typeLater = after.getClassAccess().apply(typeAccess, type.name, typeAccess);
		if (opens(typeAccess, typeLater)) hidden.add(type.name);
		if (unlocks(typeAccess, typeLater)) closed.add(type.name);
		for (MethodNode method : type.methods) {
			EntryTriple key = new EntryTriple(type.name, method.name, method.desc);
			int access = before == null ? method.access : before.getMethodAccess(key).apply(method.access, method.name, type.access);
			int later = after.getMethodAccess(key).apply(access, method.name, type.access);
			if (((access ^ later) & (CLOSED | Opcodes.ACC_PUBLIC)) == 0) continue;
			Member member = new Member(type.name, method.name, method.desc);
			if ((access & Opcodes.ACC_PUBLIC) == 0) members.add(member);
			if ((method.access & Opcodes.ACC_STATIC) == 0 && !method.name.equals("<init>") && !isFree(access) && isFree(later)) fixed.add(member);
		}
		for (FieldNode field : type.fields) {
			EntryTriple key = new EntryTriple(type.name, field.name, field.desc);
			int access = before == null ? field.access : before.getFieldAccess(key).apply(field.access, field.name, type.access);
			int later = after.getFieldAccess(key).apply(access, field.name, type.access);
			if (((access ^ later) & (CLOSED | Opcodes.ACC_PUBLIC)) != 0) members.add(new Member(type.name, field.name, field.desc));
		}
	}

	private static boolean opens(int before, int after) {
		return (before & Opcodes.ACC_PUBLIC) == 0 && (after & Opcodes.ACC_PUBLIC) != 0;
	}

	private static boolean unlocks(int before, int after) {
		return (before & Opcodes.ACC_FINAL) != 0 && (after & Opcodes.ACC_FINAL) == 0;
	}

	/** Whether a child in another package can replace the method. */
	private static boolean isFree(int access) {
		return (access & Opcodes.ACC_FINAL) == 0 && (access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) != 0;
	}

	/** Puts the members that need links into a world that already has the new mixins. */
	void addTo(World world) throws NotLiveException {
		for (Member member : members) world.widen(member.owner, member.name, member.desc);
		for (var each : interfaces.entrySet()) {
			Shape shape = world.shape(each.getKey());
			for (String type : each.getValue()) {
				if (shape == null || !shape.interfaces.contains(type)) {
					throw new NotLiveException("It makes " + CodeChanger.shortName(each.getKey()) + " a " + CodeChanger.shortName(type) + ", which only works at the start");
				}
			}
		}
	}

	/** Makes sure that a class of the mod does without what stays closed. */
	void check(Members game, ClassReader reader, Set<String> types) throws NotLiveException {
		if (closed.contains(reader.getSuperName())) throw new NotLiveException("It builds on " + CodeChanger.shortName(reader.getSuperName()) + ", which is closed after the start");
		if (hidden.isEmpty() && fixed.isEmpty()) return;
		ClassNode node = null;
		for (String type : types) {
			if (!hidden.contains(type) || samePackage(type, reader.getClassName())) continue;
			if (node == null) node = Reshaper.read(reader, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
			if (!isMixinNextTo(node, type)) throw new NotLiveException("It uses " + CodeChanger.shortName(type) + ", which is closed after the start");
		}
		for (Member member : fixed) {
			if (!game.isParent(member.owner, reader.getSuperName())) continue;
			if (node == null) node = Reshaper.read(reader, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
			if (Members.method(node, member.name, member.desc) != null) {
				throw new NotLiveException("It replaces " + member.name + " of " + CodeChanger.shortName(member.owner) + ", which is closed after the start");
			}
		}
	}

	/** The code of a mixin ends up in its targets, and they may use everything in their own package. */
	private static boolean isMixinNextTo(ClassNode node, String type) {
		if (node.invisibleAnnotations == null) return false;
		boolean found = false;
		for (AnnotationNode annotation : node.invisibleAnnotations) {
			if (!annotation.desc.equals(MIXIN) || annotation.values == null) continue;
			for (int i = 0; i < annotation.values.size(); i += 2) {
				Object key = annotation.values.get(i);
				if (!key.equals("value") && !key.equals("targets")) continue;
				for (Object target : (List<?>) annotation.values.get(i + 1)) {
					String name = target instanceof Type known ? known.getInternalName() : target.toString().replace('.', '/');
					if (!samePackage(name, type)) return false;
					found = true;
				}
			}
		}
		return found;
	}

	private static boolean samePackage(String a, String b) {
		return a.substring(0, a.lastIndexOf('/') + 1).equals(b.substring(0, b.lastIndexOf('/') + 1));
	}
}
