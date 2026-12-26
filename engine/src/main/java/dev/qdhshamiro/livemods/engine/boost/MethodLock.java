package dev.qdhshamiro.livemods.engine.boost;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Java locks by itself for a synchronized method. Code that moved out of one has to do it on its own. */
final class MethodLock {
	private MethodLock() {
	}

	/** @param isStatic whether Java would lock the class {@code owner}, otherwise the object in the first variable */
	static void add(MethodNode method, boolean isStatic, String owner) {
		int held = method.maxLocals++;
		LabelNode start = new LabelNode();
		LabelNode end = new LabelNode();
		for (AbstractInsnNode insn : method.instructions.toArray()) {
			if (insn.getOpcode() >= Opcodes.IRETURN && insn.getOpcode() <= Opcodes.RETURN) method.instructions.insertBefore(insn, leave(held));
		}
		InsnList enter = new InsnList();
		enter.add(isStatic ? new LdcInsnNode(Type.getObjectType(owner)) : new VarInsnNode(Opcodes.ALOAD, 0));
		enter.add(new InsnNode(Opcodes.DUP));
		enter.add(new VarInsnNode(Opcodes.ASTORE, held));
		enter.add(new InsnNode(Opcodes.MONITORENTER));
		enter.add(start);
		method.instructions.insert(enter);
		// comes last, so that what the method catches by itself is caught first
		method.instructions.add(end);
		method.instructions.add(leave(held));
		method.instructions.add(new InsnNode(Opcodes.ATHROW));
		method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, end, null));
		method.maxStack += 2;
	}

	private static InsnList leave(int held) {
		InsnList code = new InsnList();
		code.add(new VarInsnNode(Opcodes.ALOAD, held));
		code.add(new InsnNode(Opcodes.MONITOREXIT));
		return code;
	}
}
