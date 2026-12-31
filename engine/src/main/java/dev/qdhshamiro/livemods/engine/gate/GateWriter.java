package dev.qdhshamiro.livemods.engine.gate;

import java.util.HashMap;
import java.util.Map;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Writes the few instructions that go in front of a hook. Mixin computes the frames afterwards. */
final class GateWriter {
	private static final String GATES = Type.getInternalName(Gates.class);

	private GateWriter() {
	}

	/** {@code if (!Gates.on(gate)) { whenOff }}, where {@code whenOff} has to leave the method. */
	static void guard(MethodNode method, int gate, int hook, InsnList whenOff) {
		LabelNode open = new LabelNode();
		InsnList head = new InsnList();
		head.add(number(gate));
		head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GATES, "on", "(I)Z", false));
		head.add(new JumpInsnNode(Opcodes.IFNE, open));
		head.add(whenOff);
		head.add(open);
		if (Gates.TRACE) {
			head.add(number(hook));
			head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GATES, "ran", "(I)V", false));
		}
		method.instructions.insert(head);
	}

	/** For a hook without a switch, it only stops if its mod could not start. */
	static void guardFailed(MethodNode method, int gate) {
		LabelNode open = new LabelNode();
		InsnList head = new InsnList();
		head.add(number(gate));
		head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GATES, "hasNotFailed", "(I)Z", false));
		head.add(new JumpInsnNode(Opcodes.IFNE, open));
		head.add(returnVoid());
		head.add(open);
		method.instructions.insert(head);
	}

	/** Takes away what {@link #guard} has written, if it is there. */
	static void unguard(MethodNode method) {
		JumpInsnNode gate = gate(method);
		if (gate == null) return;
		method.instructions.remove(gate.getPrevious().getPrevious());
		method.instructions.remove(gate.getPrevious());
		for (AbstractInsnNode insn = gate; insn != gate.label; ) {
			AbstractInsnNode next = insn.getNext();
			method.instructions.remove(insn);
			insn = next;
		}
	}

	/**
	 * Closes the gate in one more case.
	 *
	 * @param condition leaves a boolean on the stack that is true if the method has to act as if its mod was off
	 */
	static void guardAlso(MethodNode method, InsnList condition) {
		JumpInsnNode gate = gate(method);
		Map<LabelNode, LabelNode> labels = new HashMap<>();
		for (AbstractInsnNode insn = gate.getNext(); insn != gate.label; insn = insn.getNext()) {
			if (insn instanceof LabelNode label) labels.put(label, new LabelNode());
		}
		InsnList also = new InsnList();
		LabelNode open = new LabelNode();
		also.add(condition);
		also.add(new JumpInsnNode(Opcodes.IFEQ, open));
		for (AbstractInsnNode insn = gate.getNext(); insn != gate.label; insn = insn.getNext()) {
			if (!(insn instanceof FrameNode) && !(insn instanceof LineNumberNode)) also.add(insn.clone(labels));
		}
		also.add(open);
		method.instructions.insert(gate.label, also);
	}

	/** @return the jump over what {@link #guard} does while the mod is off, or null */
	static JumpInsnNode gate(MethodNode method) {
		AbstractInsnNode gate = method.instructions.getFirst();
		while (gate != null && gate.getOpcode() < 0) gate = gate.getNext();
		return gate != null && gate.getNext() instanceof MethodInsnNode call && call.owner.equals(GATES) && call.name.equals("on") ? (JumpInsnNode) call.getNext() : null;
	}

	static InsnList returnVoid() {
		InsnList out = new InsnList();
		out.add(new InsnNode(Opcodes.RETURN));
		return out;
	}

	static InsnList returnTrue() {
		InsnList out = new InsnList();
		out.add(new InsnNode(Opcodes.ICONST_1));
		out.add(new InsnNode(Opcodes.IRETURN));
		return out;
	}

	static InsnList returnArgument(MethodNode method, int index) {
		Type[] args = Type.getArgumentTypes(method.desc);
		InsnList out = new InsnList();
		out.add(new VarInsnNode(args[index].getOpcode(Opcodes.ILOAD), slot(method, args, index)));
		leave(out, args[index], Type.getReturnType(method.desc));
		return out;
	}

	/** For handlers that get {@code (Object value, Class<?> wanted)} instead of {@code value instanceof wanted}. */
	static InsnList returnInstanceOf(MethodNode method) {
		if (Type.getReturnType(method.desc).getSort() != Type.BOOLEAN) return returnArgument(method, 1);
		Type[] args = Type.getArgumentTypes(method.desc);
		InsnList out = new InsnList();
		out.add(new VarInsnNode(Opcodes.ALOAD, slot(method, args, 1)));
		out.add(new VarInsnNode(Opcodes.ALOAD, slot(method, args, 0)));
		out.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "isInstance", "(Ljava/lang/Object;)Z", false));
		out.add(new InsnNode(Opcodes.IRETURN));
		return out;
	}

	/** {@code return operation.call(everything in front of it)}, the way MixinExtras hands over the original. */
	static InsnList returnOperation(MethodNode method, int operation) {
		Type[] args = Type.getArgumentTypes(method.desc);
		InsnList out = new InsnList();
		out.add(new VarInsnNode(Opcodes.ALOAD, slot(method, args, operation)));
		out.add(number(operation));
		out.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
		for (int i = 0; i < operation; i++) {
			out.add(new InsnNode(Opcodes.DUP));
			out.add(number(i));
			out.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot(method, args, i)));
			box(out, args[i]);
			out.add(new InsnNode(Opcodes.AASTORE));
		}
		out.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, args[operation].getInternalName(), "call",
				"([Ljava/lang/Object;)Ljava/lang/Object;", true));
		Type result = Type.getReturnType(method.desc);
		if (result == Type.VOID_TYPE) {
			out.add(new InsnNode(Opcodes.POP));
		} else {
			unbox(out, result);
		}
		out.add(new InsnNode(result.getOpcode(Opcodes.IRETURN)));
		return out;
	}

	/** Calls another method of the same shape with the same arguments. */
	static InsnList returnCall(MethodNode method, int opcode, String owner, String name, boolean ownerIsInterface) {
		return returnCall(method, opcode, owner, name, method.desc, ownerIsInterface);
	}

	/** @param desc of the other method, its types may only be wider */
	static InsnList returnCall(MethodNode method, int opcode, String owner, String name, String desc, boolean ownerIsInterface) {
		InsnList out = new InsnList();
		if (opcode != Opcodes.INVOKESTATIC) out.add(new VarInsnNode(Opcodes.ALOAD, 0));
		Type[] args = Type.getArgumentTypes(method.desc);
		for (int i = 0; i < args.length; i++) {
			out.add(new VarInsnNode(args[i].getOpcode(Opcodes.ILOAD), slot(method, args, i)));
		}
		out.add(new MethodInsnNode(opcode, owner, name, desc, ownerIsInterface));
		leave(out, Type.getReturnType(desc), Type.getReturnType(method.desc));
		return out;
	}

	static int slot(MethodNode method, Type[] args, int index) {
		int slot = (method.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
		for (int i = 0; i < index; i++) slot += args[i].getSize();
		return slot;
	}

	static void cast(InsnList out, Type from, Type to) {
		if (to.getSort() >= Type.ARRAY && !to.equals(from) && !to.getInternalName().equals("java/lang/Object")) {
			out.add(new TypeInsnNode(Opcodes.CHECKCAST, to.getInternalName()));
		}
	}

	static void leave(InsnList out, Type value, Type result) {
		if (result != Type.VOID_TYPE) cast(out, value, result);
		out.add(new InsnNode(result.getOpcode(Opcodes.IRETURN)));
	}

	static AbstractInsnNode number(int value) {
		if (value >= -1 && value <= 5) return new InsnNode(Opcodes.ICONST_0 + value);
		if (value <= Byte.MAX_VALUE && value >= Byte.MIN_VALUE) return new IntInsnNode(Opcodes.BIPUSH, value);
		if (value <= Short.MAX_VALUE && value >= Short.MIN_VALUE) return new IntInsnNode(Opcodes.SIPUSH, value);
		return new LdcInsnNode(value);
	}

	private static void box(InsnList out, Type type) {
		String box = boxOf(type);
		if (box == null) return;
		out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, box, "valueOf", "(" + type.getDescriptor() + ")L" + box + ";", false));
	}

	private static void unbox(InsnList out, Type type) {
		String box = boxOf(type);
		if (box == null) {
			cast(out, null, type);
			return;
		}
		out.add(new TypeInsnNode(Opcodes.CHECKCAST, box));
		out.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, box, type.getClassName() + "Value", "()" + type.getDescriptor(), false));
	}

	private static String boxOf(Type type) {
		return switch (type.getSort()) {
			case Type.BOOLEAN -> "java/lang/Boolean";
			case Type.CHAR -> "java/lang/Character";
			case Type.BYTE -> "java/lang/Byte";
			case Type.SHORT -> "java/lang/Short";
			case Type.INT -> "java/lang/Integer";
			case Type.FLOAT -> "java/lang/Float";
			case Type.LONG -> "java/lang/Long";
			case Type.DOUBLE -> "java/lang/Double";
			default -> null;
		};
	}
}
