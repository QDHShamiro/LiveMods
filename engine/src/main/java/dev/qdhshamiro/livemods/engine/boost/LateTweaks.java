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
	/**
	 * The loader knows what mods opened in these classes, but not whether that was in time. So this is how open they and
	 * their members are for Java, by the name of the class and then {@link #key}.
	 */
	private static final Map<String, Map<String, Integer>> LATE = new HashMap<>();
	private static final String ITSELF = "";

	private record File(byte[] text, String namespace) {
	}

	private record Member(String owner, String name, String desc) {
	}

	/** A class of a new mod that has its own version of a method that stays closed. */
	record Replacement(String parent, String name, String desc, String by) {
	}

	private final ClassTweaker wanted = ClassTweaker.newInstance();
	private final List<File> files = new ArrayList<>();
	private final Set<String> hidden = new HashSet<>();
	private final Set<String> closed = new HashSet<>();
	private final Set<Member> members = new HashSet<>();
	private final Set<Member> fixed = new HashSet<>();
	private final Map<String, Set<String>> interfaces = new HashMap<>();
	/** By enum the values it should have. The file only tells their names, a mixin has to make them. */
	private final Map<String, Set<String>> values = new HashMap<>();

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
		Map<String, Map<String, Integer>> flags = new HashMap<>();
		for (String target : wanted.getTargets()) {
			ClassNode type = game.raw(target);
			if (type == null) continue;
			Map<String, Integer> now = LATE.containsKey(target) ? LATE.get(target) : flags(type, real.getAccessWidener(target));
			flags.put(target, now);
			compare(type, now);
		}
		for (File file : files) ClassTweakerReader.create(real).read(file.text, file.namespace);

		// asked last, so a class that another thread loads meanwhile is either opened by the loader or counted here
		hidden.removeIf(type -> !isLoaded(type));
		closed.removeIf(type -> !isLoaded(type));
		members.removeIf(member -> !isLoaded(member.owner));
		fixed.removeIf(member -> !isLoaded(member.owner));
		flags.keySet().removeIf(type -> !isLoaded(type));
		LATE.putAll(flags);
		for (String target : wanted.getTargets()) {
			if (!isLoaded(target)) continue;
			for (var added : wanted.getEnumExtensions(target)) values.computeIfAbsent(target, any -> new HashSet<>()).add(added.getAddedConstant());
			for (var added : wanted.getInjectedInterfaces(target)) {
				if (!game.isImplemented(target, added.getInterfaceName())) interfaces.computeIfAbsent(target, any -> new HashSet<>()).add(added.getInterfaceName());
			}
		}
	}

	private static boolean isLoaded(String type) {
		return FabricLauncherBase.getLauncher().isClassLoaded(type.replace('/', '.'));
	}

	private static String key(String name, String desc) {
		return name + ' ' + desc;
	}

	/** @param before what other mods opened in time, or null */
	private static Map<String, Integer> flags(ClassNode type, AccessWidener before) {
		Map<String, Integer> flags = new HashMap<>();
		flags.put(ITSELF, before == null ? type.access : before.getClassAccess().apply(type.access, type.name, type.access));
		for (MethodNode method : type.methods) {
			flags.put(key(method.name, method.desc), before == null ? method.access
					: before.getMethodAccess(new EntryTriple(type.name, method.name, method.desc)).apply(method.access, method.name, type.access));
		}
		for (FieldNode field : type.fields) {
			flags.put(key(field.name, field.desc), before == null ? field.access
					: before.getFieldAccess(new EntryTriple(type.name, field.name, field.desc)).apply(field.access, field.name, type.access));
		}
		return flags;
	}

	/** @param now how open the class is for Java */
	private void compare(ClassNode type, Map<String, Integer> now) {
		AccessWidener after = wanted.getAccessWidener(type.name);
		if (after == null) return;
		int typeAccess = now.get(ITSELF);
		int typeLater = after.getClassAccess().apply(typeAccess, type.name, typeAccess);
		if (opens(typeAccess, typeLater)) hidden.add(type.name);
		if (unlocks(typeAccess, typeLater)) closed.add(type.name);
		for (MethodNode method : type.methods) {
			int access = now.get(key(method.name, method.desc));
			int later = after.getMethodAccess(new EntryTriple(type.name, method.name, method.desc)).apply(access, method.name, type.access);
			if (((access ^ later) & (CLOSED | Opcodes.ACC_PUBLIC)) == 0) continue;
			Member member = new Member(type.name, method.name, method.desc);
			if ((access & Opcodes.ACC_PUBLIC) == 0) members.add(member);
			if ((method.access & Opcodes.ACC_STATIC) == 0 && !method.name.equals("<init>") && !isFree(access) && isFree(later)) fixed.add(member);
		}
		for (FieldNode field : type.fields) {
			int access = now.get(key(field.name, field.desc));
			int later = after.getFieldAccess(new EntryTriple(type.name, field.name, field.desc)).apply(access, field.name, type.access);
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

	/**
	 * Java never calls what a class writes in place of a method that stays closed. Where the method can look for it
	 * itself, that is all it takes.
	 *
	 * @return the classes of the mods that do this
	 */
	List<Replacement> replacements(Members game, List<ClassReader> classes) {
		List<Replacement> found = new ArrayList<>();
		for (ClassReader reader : classes) {
			for (Member member : fixedIn(game, reader)) {
				if (canLook(game, member)) found.add(new Replacement(member.owner, member.name, member.desc, reader.getClassName()));
			}
		}
		return found;
	}

	/** @return the closed methods that this class has its own version of */
	private List<Member> fixedIn(Members game, ClassReader reader) {
		List<Member> found = new ArrayList<>();
		ClassNode node = null;
		for (Member member : fixed) {
			if (!game.isParent(member.owner, reader.getSuperName())) continue;
			if (node == null) node = Reshaper.read(reader, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
			MethodNode own = Members.method(node, member.name, member.desc);
			if (own != null && (own.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0) found.add(member);
		}
		return found;
	}

	/** Whether the code of the method can change. And Java must take a child that has a method with the same name. */
	private static boolean canLook(Members game, Member member) {
		MethodNode method = Members.method(game.raw(member.owner), member.name, member.desc);
		return (method.access & (Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0;
	}

	/** Puts the members that need links into a world that already has the new mixins. */
	void addTo(World world) throws NotLiveException {
		for (Member member : members) world.widen(member.owner, member.name, member.desc);
		checkValues(world);
		for (var each : interfaces.entrySet()) {
			Shape shape = world.shape(each.getKey());
			for (String type : each.getValue()) {
				if (shape == null || !shape.interfaces.contains(type)) {
					throw new NotLiveException("It makes " + CodeChanger.shortName(each.getKey()) + " a " + CodeChanger.shortName(type) + ", which only works at the start");
				}
			}
		}
	}

	private void checkValues(World world) throws NotLiveException {
		for (var each : values.entrySet()) {
			Shape shape = world.shape(each.getKey());
			for (String name : each.getValue()) {
				if (shape == null || shape.slotsWith(name, 'L' + each.getKey() + ';') == null) {
					throw new NotLiveException("It adds a value to " + CodeChanger.shortName(each.getKey()) + ", which only works at the start");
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
		for (Member member : fixedIn(game, reader)) {
			if (!canLook(game, member)) throw new NotLiveException("It replaces " + member.name + " of " + CodeChanger.shortName(member.owner) + ", which is closed after the start");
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
