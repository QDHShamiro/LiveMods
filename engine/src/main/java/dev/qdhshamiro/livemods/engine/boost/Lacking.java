package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import dev.qdhshamiro.livemods.engine.gate.GateExtension;

/**
 * What a constructor got is gone afterwards. So a mod that keeps some of it in a field of its own has nothing there for
 * objects that are older than the mod. Its hooks that need the field act switched off for these objects, all others run.
 */
final class Lacking {
	private static final Handle LACKS = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(Links.class), "lacks",
			MethodType.methodType(CallSite.class, Lookup.class, String.class, MethodType.class, String.class, String[].class).toMethodDescriptorString(), false);
	private static final String LOST = "lost";
	/** Asks only about objects for which a hook has failed. */
	static final String BROKEN = "broken";

	/**
	 * What a method needs, each by name and desc.
	 *
	 * @param lost   fields that no old object has
	 * @param unsure fields that old objects get from hooks that run later, if those do not fail
	 */
	record Needs(List<String> lost, List<String> unsure) {
		/** Lets the method act switched off for objects that have nothing in one of these fields. */
		void close(MethodNode method, String owner) {
			if (!lost.isEmpty()) GateExtension.closeAlso(method, ask(LOST, owner, lost));
			if (!unsure.isEmpty()) GateExtension.closeAlso(method, ask(BROKEN, owner, unsure));
		}

		private static InsnList ask(String name, String owner, List<String> fields) {
			Object[] arguments = new Object[fields.size() + 1];
			arguments[0] = owner;
			for (int i = 0; i < fields.size(); i++) arguments[i + 1] = fields.get(i);
			InsnList code = new InsnList();
			code.add(new VarInsnNode(Opcodes.ALOAD, 0));
			code.add(new InvokeDynamicInsnNode(name, "(L" + owner + ";)Z", LACKS, arguments));
			return code;
		}
	}

	private final ClassNode node;
	private final Set<String> added;

	/**
	 * @param node  the class with the hooks of the new mods
	 * @param added name and desc of the fields that they bring for each object
	 */
	Lacking(ClassNode node, Set<String> added) {
		this.node = node;
		this.added = added;
	}

	/**
	 * @param lost         name and desc of the hooks in constructors that never run for old objects
	 * @param sure         those that do
	 * @param constructors for each constructor the hooks that fill fields. Nobody knows which one has made an old object
	 * @return by name and desc what a method needs
	 */
	Map<String, Needs> find(Set<String> lost, Set<String> sure, List<Set<String>> constructors) {
		Set<String> late = filledBy(sure);
		Set<String> gone = filledBy(lost);
		// if one constructor leaves a field empty, the mod knows that this can happen
		Set<String> always = constructors.isEmpty() ? new HashSet<>() : filledBy(constructors.get(0));
		for (Set<String> hooks : constructors) always.retainAll(filledBy(hooks));
		always.removeAll(late);
		gone.addAll(always);
		late.removeAll(gone);
		Map<String, Needs> needs = new HashMap<>();
		if (gone.isEmpty() && late.isEmpty()) return needs;
		for (MethodNode method : node.methods) {
			String name = method.name + method.desc;
			if ((method.access & Opcodes.ACC_STATIC) != 0 || !GateExtension.hasSwitch(method)) continue;
			if (lost.contains(name) || constructors.stream().anyMatch(hooks -> hooks.contains(name))) continue;
			Set<String> needed = neededBy(method);
			List<String> never = needed.stream().filter(gone::contains).toList();
			List<String> maybe = needed.stream().filter(late::contains).toList();
			if (!never.isEmpty() || !maybe.isEmpty()) needs.put(name, new Needs(never, maybe));
		}
		return needs;
	}

	/** @return the fields that these hooks write */
	private Set<String> filledBy(Set<String> hooks) {
		Set<String> fields = new HashSet<>();
		for (MethodNode method : node.methods) {
			if (!hooks.contains(method.name + method.desc)) continue;
			for (AbstractInsnNode insn : codeOf(method)) {
				if (insn.getOpcode() == Opcodes.PUTFIELD && isAdded((FieldInsnNode) insn)) fields.add(name((FieldInsnNode) insn));
			}
		}
		return fields;
	}

	private Set<String> neededBy(MethodNode method) {
		Set<String> needed = new TreeSet<>();
		Set<String> ready = new HashSet<>();
		for (AbstractInsnNode insn : codeOf(method)) {
			if (!(insn instanceof FieldInsnNode field) || !isAdded(field) || field.desc.equals("Z")) continue;
			boolean isNumber = Type.getType(field.desc).getSort() < Type.ARRAY;
			if (insn.getOpcode() == Opcodes.GETFIELD) needed.add(name(field));
			// it counts with the old value, or it knows that there may be nothing
			if (isNumber ? insn.getOpcode() == Opcodes.PUTFIELD : isChecked(field)) ready.add(name(field));
		}
		needed.removeAll(ready);
		return needed;
	}

	/** Whether the next thing is to look if there is something at all. */
	private static boolean isChecked(FieldInsnNode field) {
		AbstractInsnNode next = next(field);
		if (next instanceof VarInsnNode store && store.getOpcode() == Opcodes.ASTORE) {
			for (AbstractInsnNode insn = next; insn != null; insn = insn.getNext()) {
				if (insn.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) insn).var == store.var && isCheck(next(insn))) return true;
			}
		}
		return isCheck(next);
	}

	private static boolean isCheck(AbstractInsnNode insn) {
		return insn != null && (insn.getOpcode() == Opcodes.IFNULL || insn.getOpcode() == Opcodes.IFNONNULL);
	}

	private static AbstractInsnNode next(AbstractInsnNode insn) {
		do {
			insn = insn.getNext();
		} while (insn != null && insn.getOpcode() < 0);
		return insn;
	}

	private boolean isAdded(FieldInsnNode field) {
		return field.owner.equals(node.name) && added.contains(name(field));
	}

	private static String name(FieldInsnNode field) {
		return field.name + field.desc;
	}

	/** The method with everything of the mods that it calls in the class. */
	private List<AbstractInsnNode> codeOf(MethodNode method) {
		Set<MethodNode> seen = new HashSet<>(List.of(method));
		Deque<MethodNode> open = new ArrayDeque<>(seen);
		List<AbstractInsnNode> code = new ArrayList<>();
		while (!open.isEmpty()) {
			for (AbstractInsnNode insn : open.pop().instructions) {
				code.add(insn);
				if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) {
					follow(call.name, call.desc, seen, open);
				} else if (insn instanceof InvokeDynamicInsnNode dynamic) {
					for (Object value : dynamic.bsmArgs) {
						if (value instanceof Handle handle && handle.getOwner().equals(node.name)) follow(handle.getName(), handle.getDesc(), seen, open);
					}
				}
			}
		}
		return code;
	}

	private void follow(String name, String desc, Set<MethodNode> seen, Deque<MethodNode> open) {
		MethodNode method = Members.method(node, name, desc);
		if (method != null && Rebuild.mixinOf(method.visibleAnnotations) != null && seen.add(method)) open.add(method);
	}
}
