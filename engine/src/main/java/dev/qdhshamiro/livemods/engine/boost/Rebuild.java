package dev.qdhshamiro.livemods.engine.boost;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.util.Annotations;

import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/**
 * Puts all mixins into the class from before Mixin, the old ones together with the new ones, like a normal start does.
 * New mixins on top of a finished class would miss the places that other mods have already changed.
 */
final class Rebuild {
	/** One instruction of what prepares added fields. {@code field} is name and desc if it writes one of the class. */
	record Step(int opcode, String field) {
		/** @param names see {@link Names#change} */
		static List<Step> of(InsnList code, String owner, Map<String, String> names) {
			List<Step> steps = new ArrayList<>();
			for (AbstractInsnNode insn : code) {
				if (insn.getOpcode() < 0 || insn.getOpcode() == Opcodes.RETURN) continue;
				String written = null;
				if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(owner)) {
					written = names.getOrDefault(field.name + field.desc, field.name) + field.desc;
				}
				steps.add(new Step(insn.getOpcode(), written));
			}
			return steps;
		}
	}

	/** What one join prepares, and the mixins that joined then. */
	record Prepared(Set<String> mixins, List<Step> steps) {
	}

	private final Shape shape;
	private final LateMixins mixin;
	private final SortedSet<IMixinInfo> all;
	private final Set<String> added;
	/** What the members of a mixin are called in its own file. */
	private final Map<String, List<String>> members = new HashMap<>();

	/**
	 * @param all   every mixin for the class
	 * @param added the ones that join now
	 */
	Rebuild(Shape shape, LateMixins mixin, SortedSet<IMixinInfo> all, Collection<IMixinInfo> added) {
		this.shape = shape;
		this.mixin = mixin;
		this.all = all;
		this.added = added.stream().map(IMixinInfo::getClassName).collect(Collectors.toSet());
	}

	/** @return the class without any mixins */
	ClassNode before() throws NotLiveException {
		try {
			byte[] code = FabricLauncherBase.getLauncher().getClassByteArray(shape.type.getName(), true);
			if (code != null) return Reshaper.read(code, ClassReader.EXPAND_FRAMES);
		} catch (IOException e) {
			throw new NotLiveException("its file cannot be read", e);
		}
		throw new NotLiveException("it has no file");
	}

	/** Something else than Mixin may have changed the class. That would get lost. */
	void check() throws NotLiveException {
		if (shape.difference == null) {
			SortedSet<IMixinInfo> old = new TreeSet<>(all);
			old.removeIf(each -> added.contains(each.getClassName()) || shape.late.contains(each.getClassName()));
			old.addAll(mixin.retiredIn(shape.type.getName(), Reshaper.read(shape.original, ClassReader.SKIP_CODE)));
			ClassNode node = before();
			if (!old.isEmpty()) mixin.apply(node, old);
			String difference = Fingerprint.difference(Reshaper.read(Reshaper.write(node), 0), Reshaper.read(shape.original, 0));
			shape.difference = difference == null ? "" : difference;
		}
		if (!shape.difference.isEmpty()) throw new NotLiveException(shape.difference + " is not what Mixin made of it");
	}

	/**
	 * @param layered  the new mixins on top of the finished class, for the names in {@code prepares}
	 * @param prepares code of the new mixins that is needed apart from the class
	 * @param fields   the part of it that is also in the constructors, may be empty
	 */
	ClassNode run(ClassNode layered, List<InsnList> prepares, InsnList fields) throws NotLiveException {
		ClassNode node = before();
		mixin.apply(node, all);
		Map<String, String> old = oldNames(node);
		Map<String, String> names = namesIn(node, old, layered);
		Names.change(node, old);
		for (IMixinInfo each : all) mixin.rename(each, old);

		List<Step> steps = new ArrayList<>();
		for (Prepared each : shape.prepared) {
			if (!each.mixins.stream().allMatch(mixin::isRetired)) steps.addAll(each.steps);
		}
		steps.addAll(Step.of(fields, node.name, names));
		for (Step step : steps) {
			if (step.field != null && find(shape.loaded.fields, step.field)) throw new NotLiveException("a mod prepares " + step.field + ", which is not its own");
		}
		for (MethodNode method : node.methods) {
			if (method.name.equals("<init>")) removePreparation(method, node.name, steps);
		}
		for (InsnList code : prepares) Names.change(code, node.name, names);
		return node;
	}

	private static boolean find(List<FieldNode> fields, String wanted) {
		return fields.stream().anyMatch(field -> wanted.equals(field.name + field.desc));
	}

	/** Old objects and old code know the members by the names from last time. */
	private Map<String, String> oldNames(ClassNode node) throws NotLiveException {
		ClassNode last = Reshaper.read(shape.complete, ClassReader.SKIP_CODE);
		Set<String> taken = new HashSet<>();
		Map<String, List<String>> known = new HashMap<>();
		Stream.concat(last.methods.stream(), shape.loaded.methods.stream()).forEach(method -> {
			if (taken.add(method.name + method.desc)) known.computeIfAbsent(key(method), key -> new ArrayList<>()).add(method.name);
		});
		for (FieldNode field : last.fields) {
			if (taken.add(field.name + field.desc)) known.computeIfAbsent(key(field), key -> new ArrayList<>()).add(field.name);
		}
		for (FieldNode field : shape.loaded.fields) taken.add(field.name + field.desc);
		Map<String, List<String>> next = new HashMap<>();
		Map<String, String> descs = new HashMap<>();
		for (MethodNode method : node.methods) {
			if (!Names.isInvented(method.name) && known.getOrDefault(key(method), List.of()).stream().noneMatch(Names::isFree)) continue;
			next.computeIfAbsent(key(method), key -> new ArrayList<>()).add(method.name);
			descs.put(key(method), method.desc);
		}
		for (FieldNode field : node.fields) {
			boolean isNew = added.contains(mixinOf(field.visibleAnnotations));
			if (!isNew && known.getOrDefault(key(field), List.of()).size() != 1) throw new NotLiveException("the field " + field.name + " has a new name");
			if (isNew && !Names.isInvented(field.name)) continue;
			next.computeIfAbsent(key(field), key -> new ArrayList<>()).add(field.name);
			descs.put(key(field), field.desc);
		}

		Map<String, String> names = new HashMap<>();
		Set<String> given = new HashSet<>();
		// the longer number is the later one
		Comparator<String> age = Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder());
		next.forEach((key, now) -> {
			List<String> then = known.getOrDefault(key, List.of()).stream().sorted(age).toList();
			now.sort(age);
			// of several wrapped versions the first is always the one of the game, for all else it is not clear which is which
			boolean clear = now.size() == 1 && then.size() == 1 || now.get(0).contains("$mixinextras$wrapped$");
			String desc = descs.get(key);
			for (int i = 0; i < now.size(); i++) {
				String name = now.get(i);
				if (clear && i < then.size()) {
					given.add(then.get(i) + desc);
					if (!name.equals(then.get(i))) names.put(name + desc, then.get(i));
				} else if (taken.contains(name + desc)) {
					names.put(name + desc, Names.free(name, desc, taken));
				}
			}
		});
		// if a new mod has its turn before an old one, it is the one that gets the simple name
		for (MethodNode method : node.methods) {
			if (!added.contains(mixinOf(method.visibleAnnotations)) || names.containsKey(method.name + method.desc) || !given.contains(method.name + method.desc)) continue;
			if ((method.access & Opcodes.ACC_PRIVATE) == 0) throw new NotLiveException("two mods add " + method.name);
			names.put(method.name + method.desc, Names.free(method.name, method.desc, taken));
		}
		for (FieldNode field : node.fields) {
			if (!added.contains(mixinOf(field.visibleAnnotations)) || names.containsKey(field.name + field.desc) || !given.contains(field.name + field.desc)) continue;
			if ((field.access & Opcodes.ACC_PRIVATE) == 0) throw new NotLiveException("two mods add " + field.name);
			names.put(field.name + field.desc, Names.free(field.name, field.desc, taken));
		}
		// what a mod had here that is gone now stays in the class for good, with what its objects have in there
		for (FieldNode field : node.fields) {
			if (isLeftOver(field) && !names.containsKey(field.name + field.desc)) names.put(field.name + field.desc, Names.free(field.name, field.desc, taken));
		}
		return names;
	}

	private boolean isLeftOver(FieldNode field) {
		if ((field.access & Opcodes.ACC_PRIVATE) == 0 || !added.contains(mixinOf(field.visibleAnnotations))) return false;
		FieldNode old = Members.field(shape.loaded, field.name, field.desc);
		return old != null && mixin.isRetired(mixinOf(old.visibleAnnotations));
	}

	/**
	 * @param old what {@code wanted} will change, see {@link #oldNames}
	 * @return by the names of the added members in one version what they are called in the other
	 */
	private Map<String, String> namesIn(ClassNode wanted, Map<String, String> old, ClassNode from) throws NotLiveException {
		Map<String, String> there = new HashMap<>();
		for (MethodNode method : wanted.methods) {
			if (added.contains(mixinOf(method.visibleAnnotations))) there.put(key(method), old.getOrDefault(method.name + method.desc, method.name));
		}
		for (FieldNode field : wanted.fields) {
			if (added.contains(mixinOf(field.visibleAnnotations))) there.put(key(field), old.getOrDefault(field.name + field.desc, field.name));
		}
		Map<String, String> names = new HashMap<>();
		for (MethodNode method : from.methods) {
			if (added.contains(mixinOf(method.visibleAnnotations))) rename(names, method.name, method.desc, there.get(key(method)));
		}
		for (FieldNode field : from.fields) {
			if (added.contains(mixinOf(field.visibleAnnotations))) rename(names, field.name, field.desc, there.get(key(field)));
		}
		if (names.containsValue(null)) throw new NotLiveException("the names of what the mod adds are not clear");
		for (MethodNode method : from.methods) {
			if (!isHelper(method)) continue;
			String next = sameHelper(method, wanted, old);
			if (next != null && !next.equals(method.name)) names.put(method.name + method.desc, next);
		}
		return names;
	}

	/** MixinExtras makes methods that only hand on to the original call. They have a number, but do not say which mod they are for. */
	private static boolean isHelper(MethodNode method) {
		return Names.isInvented(method.name) && mixinOf(method.visibleAnnotations) == null;
	}

	/** @return one that does the same, no matter which of several it is */
	private static String sameHelper(MethodNode method, ClassNode wanted, Map<String, String> old) {
		String code = Fingerprint.of(method);
		return wanted.methods.stream()
				.filter(each -> each.desc.equals(method.desc) && isHelper(each) && Names.plain(each.name).equals(Names.plain(method.name)) && Fingerprint.of(each).equals(code))
				.map(each -> old.getOrDefault(each.name + each.desc, each.name))
				.min(Comparator.comparing((String name) -> !name.equals(method.name))).orElse(null);
	}

	private static void rename(Map<String, String> names, String name, String desc, String next) {
		if (Names.isMixin(name) || next != null && !next.equals(name)) names.put(name + desc, next);
	}

	/** @return the same for one member in each version of the class */
	private String key(MethodNode method) {
		String mixin = mixinOf(method.visibleAnnotations);
		return mixin + ' ' + (method.access & Opcodes.ACC_STATIC) + original(mixin, method.name) + method.desc;
	}

	private String key(FieldNode field) {
		String mixin = mixinOf(field.visibleAnnotations);
		return mixin + ' ' + original(mixin, field.name) + field.desc;
	}

	private String original(String mixin, String name) {
		return Names.isMixin(name) ? Names.original(name, members.computeIfAbsent(String.valueOf(mixin), this::membersOf)) : Names.plain(name);
	}

	private List<String> membersOf(String mixin) {
		for (IMixinInfo each : all) {
			if (!each.getClassName().equals(mixin)) continue;
			ClassNode node = each.getClassNode(ClassReader.SKIP_CODE);
			return Stream.concat(node.methods.stream().map(method -> method.name), node.fields.stream().map(field -> field.name)).toList();
		}
		return List.of();
	}

	static String mixinOf(List<AnnotationNode> annotations) {
		String wanted = Type.getDescriptor(MixinMerged.class);
		for (AnnotationNode annotation : annotations == null ? Collections.<AnnotationNode>emptyList() : annotations) {
			if (annotation.desc.equals(wanted)) return Annotations.getValue(annotation, "mixin");
		}
		return null;
	}

	/** Fields of mods that join late are prepared when somebody looks at them, not by the constructors. */
	private static void removePreparation(MethodNode constructor, String owner, List<Step> steps) throws NotLiveException {
		boolean any = false;
		boolean all = true;
		AbstractInsnNode next = null;
		for (int i = steps.size() - 1; i >= 0; i--) {
			Step step = steps.get(i);
			if (step.field != null) {
				next = lastWrite(constructor, owner, step.field);
				any |= next != null;
				all &= next != null;
			}
			if (next == null && !all) continue;
			if (next == null || next.getOpcode() != step.opcode) throw new NotLiveException("its constructor cannot be taken apart");
			AbstractInsnNode done = next;
			do {
				next = next.getPrevious();
			} while (next != null && next.getOpcode() < 0);
			constructor.instructions.remove(done);
		}
		// a constructor that calls another one of the class prepares nothing itself
		if (any && !all) throw new NotLiveException("its constructor cannot be taken apart");
	}

	private static AbstractInsnNode lastWrite(MethodNode constructor, String owner, String wanted) {
		for (AbstractInsnNode insn = constructor.instructions.getLast(); insn != null; insn = insn.getPrevious()) {
			if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(owner) && wanted.equals(field.name + field.desc)) return insn;
		}
		return null;
	}
}
