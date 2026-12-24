package dev.qdhshamiro.livemods.engine.gate;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.injection.points.BeforeFieldAccess;
import org.spongepowered.asm.mixin.injection.struct.InjectionNodes.InjectionNode;
import org.spongepowered.asm.mixin.injection.struct.Target;

/** The instruction a redirect threw out, described so that the handler can do it again when its mod is off. */
record RedirectTarget(Action action, int opcode, String owner, String name, String desc, boolean isInterface) {
	enum Action { INVOKE, FIELD, ARRAY_GET, ARRAY_SET, ARRAY_LENGTH, NEW, INSTANCEOF }

	/** Has to run before the redirect is applied. @return null if this kind of instruction is not known */
	static RedirectTarget read(Target target, InjectionNode node, MethodNode handler) {
		AbstractInsnNode insn = node.getCurrentTarget();
		if (insn instanceof MethodInsnNode call) {
			return new RedirectTarget(Action.INVOKE, call.getOpcode(), call.owner, call.name, call.desc, call.itf);
		}
		if (insn instanceof FieldInsnNode field) return readField(target, node, field, Type.getReturnType(handler.desc));
		if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.INSTANCEOF) {
			return new RedirectTarget(Action.INSTANCEOF, type.getOpcode(), type.desc, "", "", false);
		}
		if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW) {
			MethodInsnNode init = target.findInitNodeFor(type);
			if (init != null) return new RedirectTarget(Action.NEW, Opcodes.NEW, init.owner, init.name, init.desc, false);
		}
		return null;
	}

	private static RedirectTarget readField(Target target, InjectionNode node, FieldInsnNode field, Type result) {
		Type type = Type.getType(field.desc);
		if (type.getSort() != Type.ARRAY || result.getSort() == Type.ARRAY) {
			return new RedirectTarget(Action.FIELD, field.getOpcode(), field.owner, field.name, field.desc, false);
		}

		Integer wanted = node.getDecoration("opcode");
		Action action = Action.ARRAY_GET;
		int opcode = type.getElementType().getOpcode(Opcodes.IALOAD);
		if (result == Type.VOID_TYPE) {
			action = Action.ARRAY_SET;
			opcode = type.getElementType().getOpcode(Opcodes.IASTORE);
		} else if (wanted != null && wanted == Opcodes.ARRAYLENGTH) {
			action = Action.ARRAY_LENGTH;
			opcode = Opcodes.ARRAYLENGTH;
		}
		int fuzz = node.getDecoration("fuzz", BeforeFieldAccess.ARRAY_SEARCH_FUZZ_DEFAULT);
		AbstractInsnNode access = BeforeFieldAccess.findArrayNode(target.insns, field, opcode, fuzz);
		return access == null ? null : new RedirectTarget(action, opcode, field.owner, field.name, field.desc, false);
	}

	/** Does what the game did, with the arguments of the handler, and leaves the handler. */
	InsnList replay(MethodNode handler, String thisClass) {
		InsnList out = new InsnList();
		Type result = Type.getReturnType(handler.desc);
		switch (action) {
			case INVOKE -> {
				int first = 0;
				if (opcode != Opcodes.INVOKESTATIC) {
					// super.foo() is only legal on this class itself, the handler may see a wider type
					load(out, handler, first++, Type.getObjectType(opcode == Opcodes.INVOKESPECIAL ? thisClass : owner));
				}
				loadAll(out, handler, first, Type.getArgumentTypes(desc));
				out.add(new MethodInsnNode(opcode, owner, name, desc, isInterface));
				GateWriter.leave(out, Type.getReturnType(desc), result);
			}
			case FIELD -> {
				int first = 0;
				Type type = Type.getType(desc);
				if (opcode == Opcodes.GETFIELD || opcode == Opcodes.PUTFIELD) load(out, handler, first++, Type.getObjectType(owner));
				boolean put = opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC;
				if (put) load(out, handler, first, type);
				out.add(new FieldInsnNode(opcode, owner, name, desc));
				GateWriter.leave(out, put ? Type.VOID_TYPE : type, result);
			}
			case ARRAY_GET, ARRAY_SET, ARRAY_LENGTH -> replayArray(out, handler, result);
			case NEW -> {
				out.add(new TypeInsnNode(Opcodes.NEW, owner));
				out.add(new InsnNode(Opcodes.DUP));
				loadAll(out, handler, 0, Type.getArgumentTypes(desc));
				out.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, name, desc, false));
				GateWriter.leave(out, Type.getObjectType(owner), result);
			}
			case INSTANCEOF -> {
				if (result.getSort() == Type.BOOLEAN) {
					load(out, handler, 0, Type.getType(Object.class));
					out.add(new TypeInsnNode(Opcodes.INSTANCEOF, owner));
				} else {
					load(out, handler, 1, Type.getType(Class.class));
				}
				out.add(new InsnNode(result.getOpcode(Opcodes.IRETURN)));
			}
		}
		return out;
	}

	private void replayArray(InsnList out, MethodNode handler, Type result) {
		Type array = Type.getType(desc);
		int indices = array.getDimensions() - (action == Action.ARRAY_LENGTH ? 1 : 0);
		load(out, handler, 0, array);
		for (int i = 1; i <= indices; i++) {
			load(out, handler, i, Type.INT_TYPE);
			if (i < array.getDimensions()) out.add(new InsnNode(Opcodes.AALOAD));
		}
		Type element = array.getElementType();
		if (action == Action.ARRAY_SET) load(out, handler, indices + 1, element);
		out.add(new InsnNode(opcode));
		Type value = switch (action) {
			case ARRAY_SET -> Type.VOID_TYPE;
			case ARRAY_LENGTH -> Type.INT_TYPE;
			default -> element;
		};
		GateWriter.leave(out, value, result);
	}

	private static void loadAll(InsnList out, MethodNode handler, int first, Type[] wanted) {
		for (int i = 0; i < wanted.length; i++) load(out, handler, first + i, wanted[i]);
	}

	private static void load(InsnList out, MethodNode handler, int index, Type wanted) {
		Type[] args = Type.getArgumentTypes(handler.desc);
		out.add(new VarInsnNode(args[index].getOpcode(Opcodes.ILOAD), GateWriter.slot(handler, args, index)));
		GateWriter.cast(out, args[index], wanted);
	}
}
