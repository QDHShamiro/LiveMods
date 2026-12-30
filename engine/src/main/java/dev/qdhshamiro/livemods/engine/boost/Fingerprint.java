package dev.qdhshamiro.livemods.engine.boost;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import dev.qdhshamiro.livemods.engine.gate.Gates;

/** Tells whether two versions of a class do the same, no matter which numbers Mixin used. */
final class Fingerprint {
	private static final String GATES = Type.getInternalName(Gates.class);

	private Fingerprint() {
	}

	/** @return a method that differs, or null if both are the same. What runs when the class starts does not count */
	static String difference(ClassNode a, ClassNode b) {
		Map<String, List<String>> left = methods(a);
		Map<String, List<String>> right = methods(b);
		Set<String> names = new HashSet<>(left.keySet());
		names.addAll(right.keySet());
		for (String name : names) {
			if (!left.getOrDefault(name, List.of()).equals(right.getOrDefault(name, List.of()))) return name;
		}
		return null;
	}

	private static Map<String, List<String>> methods(ClassNode node) {
		Map<String, List<String>> all = new HashMap<>();
		for (MethodNode method : node.methods) {
			if (!method.name.equals("<clinit>")) all.computeIfAbsent(Names.plain(method.name) + method.desc, key -> new ArrayList<>()).add(of(method));
		}
		all.values().forEach(list -> list.sort(null));
		return all;
	}

	/** @return what the method does, the same text for every method that does the same */
	static String of(MethodNode method) {
		StringBuilder text = new StringBuilder();
		int last = 0;
		for (AbstractInsnNode insn : method.instructions) {
			if (insn.getOpcode() < 0) continue;
			if (insn instanceof MethodInsnNode call && call.owner.equals(GATES) && call.name.equals("ran")) {
				text.setLength(last); // the number of the hook
				continue;
			}
			last = text.length();
			text.append(insn instanceof MethodInsnNode ? Names.sameCall(insn.getOpcode()) : insn.getOpcode()).append(' ');
			if (insn instanceof MethodInsnNode call) text.append(call.owner).append('.').append(Names.plain(call.name)).append(call.desc);
			else if (insn instanceof FieldInsnNode field) text.append(field.owner).append('.').append(Names.plain(field.name)).append(field.desc);
			else if (insn instanceof TypeInsnNode type) text.append(type.desc);
			else if (insn instanceof LdcInsnNode constant) append(text, constant.cst);
			else if (insn instanceof IntInsnNode number) text.append(number.operand);
			else if (insn instanceof VarInsnNode variable) text.append(variable.var);
			else if (insn instanceof IincInsnNode add) text.append(add.var).append('+').append(add.incr);
			else if (insn instanceof MultiANewArrayInsnNode array) text.append(array.desc).append(array.dims);
			else if (insn instanceof InvokeDynamicInsnNode dynamic) {
				text.append(dynamic.name).append(dynamic.desc);
				append(text, dynamic.bsm);
				for (Object argument : dynamic.bsmArgs) append(text, argument);
			}
			text.append('\n');
		}
		return text.toString();
	}

	private static void append(StringBuilder text, Object value) {
		if (value instanceof Handle handle) {
			int tag = handle.getTag() == Opcodes.H_INVOKESPECIAL ? Opcodes.H_INVOKEVIRTUAL : handle.getTag();
			text.append(' ').append(tag).append(handle.getOwner()).append('.').append(Names.plain(handle.getName())).append(handle.getDesc());
		} else {
			text.append(' ').append(value.getClass().getSimpleName()).append(value);
		}
	}
}
