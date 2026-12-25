package dev.qdhshamiro.livemods.engine.gate;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds mods that take something away from the game while a class or an object of it is made, for example the table of
 * sines, because they have something better. Their hooks can go off, but what the game needs then never comes back.
 */
final class Emptied {
	private Emptied() {
	}

	/** @param isGame whether a field is one the game had before the mods came */
	static boolean by(ClassNode node, MethodNode hook, Kind kind, Predicate<FieldInsnNode> isGame) {
		return switch (kind) {
			case INJECT, MODIFY_ARGS -> empties(node, hook, isGame, new HashSet<>());
			case REDIRECT -> empties(node, hook, isGame, new HashSet<>()) || returnsNull(hook);
			case MODIFY_ARG, MODIFY_VARIABLE, MODIFY_EXPRESSION_VALUE, WRAP_OPERATION -> returnsNull(hook);
			default -> false;
		};
	}

	private static boolean empties(ClassNode node, MethodNode method, Predicate<FieldInsnNode> isGame, Set<MethodNode> seen) {
		if (!seen.add(method)) return false;
		for (AbstractInsnNode insn : method.instructions) {
			if (insn instanceof FieldInsnNode field && field.owner.equals(node.name)) {
				boolean writes = field.getOpcode() == Opcodes.PUTFIELD || field.getOpcode() == Opcodes.PUTSTATIC;
				if (writes && isNull(field) && isGame.test(field)) return true;
			} else if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) {
				for (MethodNode helper : node.methods) {
					// the game's own methods know what they do
					if (helper.name.equals(call.name) && helper.desc.equals(call.desc) && GateExtension.isMerged(helper) && empties(node, helper, isGame, seen)) return true;
				}
			}
		}
		return false;
	}

	/** One that only does so now and then, for example in a replay, takes nothing away from the normal game. */
	private static boolean returnsNull(MethodNode method) {
		boolean found = false;
		for (AbstractInsnNode insn : method.instructions) {
			if (insn.getOpcode() != Opcodes.ARETURN) continue;
			if (!isNull(insn)) return false;
			found = true;
		}
		return found;
	}

	/** Whether the value this instruction takes is always null. */
	private static boolean isNull(AbstractInsnNode user) {
		AbstractInsnNode before = user.getPrevious();
		// labels are in between because of the line numbers
		while (before != null && (before.getOpcode() < 0 || before.getOpcode() == Opcodes.CHECKCAST)) before = before.getPrevious();
		return before != null && before.getOpcode() == Opcodes.ACONST_NULL;
	}
}
