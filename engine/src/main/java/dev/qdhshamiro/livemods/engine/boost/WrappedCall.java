package dev.qdhshamiro.livemods.engine.boost;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.util.Annotations;

/**
 * A hook around a call that gives nothing back. Some only use it to do something at that moment, and always make the call
 * as it was. When the game has made that call long ago, such a hook can still do its own part.
 */
final class WrappedCall {
	private static final String ANNOTATION = "/wrapoperation/WrapOperation;";
	private static final String METHOD = "/wrapmethod/WrapMethod;";
	private static final String OPERATION = "/wrapoperation/Operation";
	private static final Set<Integer> PUTS_TOGETHER = Set.of(Opcodes.DUP, Opcodes.AASTORE, Opcodes.BIPUSH, Opcodes.SIPUSH,
			Opcodes.ICONST_0, Opcodes.ICONST_1, Opcodes.ICONST_2, Opcodes.ICONST_3, Opcodes.ICONST_4, Opcodes.ICONST_5);

	private WrappedCall() {
	}

	/** @return where the hook is, or null if it is no such hook or changes something about the call */
	static List<String> places(MethodNode hook) {
		AnnotationNode wrap = Marks.of(hook, ANNOTATION);
		return wrap == null || !hook.desc.endsWith(")V") || handedOn(hook) == null ? null : Annotations.getValue(wrap, "method", true);
	}

	/** @return the methods that the hook is around, or null if it is no such hook or changes something about them */
	static List<String> methods(MethodNode hook) {
		AnnotationNode wrap = Marks.of(hook, METHOD);
		return wrap == null || !hook.desc.endsWith(")V") || handedOn(hook) == null ? null : Annotations.getValue(wrap, "method", true);
	}

	/** @return the instructions that only read an argument for the call, or null if that is not all that happens to it */
	static List<VarInsnNode> handedOn(MethodNode hook) {
		MethodInsnNode call = onlyCall(hook);
		if (call == null) return null;
		List<VarInsnNode> read = new ArrayList<>();
		AbstractInsnNode insn = call.getPrevious();
		for (; insn != null && insn.getOpcode() != Opcodes.ANEWARRAY; insn = insn.getPrevious()) {
			if (insn instanceof VarInsnNode local) read.add(0, local);
			else if (insn.getOpcode() >= 0 && !PUTS_TOGETHER.contains(insn.getOpcode()) && !isBoxing(insn)) return null;
		}
		return insn != null && read.stream().map(local -> local.var).toList().equals(slots(hook)) ? read : null;
	}

	/** @return the call if the hook always makes it and has not touched its arguments before */
	private static MethodInsnNode onlyCall(MethodNode hook) {
		MethodInsnNode found = null;
		List<Integer> arguments = slots(hook);
		for (AbstractInsnNode insn : hook.instructions) {
			if (insn instanceof MethodInsnNode call && call.owner.endsWith(OPERATION)) {
				if (found != null) return null;
				found = call;
			}
			if (found != null) continue;
			if (insn instanceof JumpInsnNode || insn instanceof TableSwitchInsnNode || insn instanceof LookupSwitchInsnNode || insn.getOpcode() == Opcodes.ATHROW) return null;
			if (insn instanceof VarInsnNode local && local.getOpcode() >= Opcodes.ISTORE && arguments.contains(local.var)) return null;
			if (insn instanceof IincInsnNode local && arguments.contains(local.var)) return null;
		}
		return found;
	}

	private static boolean isBoxing(AbstractInsnNode insn) {
		return insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.startsWith("java/lang/") && call.name.equals("valueOf");
	}

	/** @return where the hook has the arguments of the call */
	private static List<Integer> slots(MethodNode hook) {
		List<Integer> slots = new ArrayList<>();
		int slot = (hook.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
		for (Type argument : Type.getArgumentTypes(hook.desc)) {
			if (isOperation(argument.getDescriptor())) break;
			slots.add(slot);
			slot += argument.getSize();
		}
		return slots;
	}

	static boolean isOperation(String desc) {
		return desc.endsWith(OPERATION + ';');
	}

	/** @return a call that does nothing, because the game has made it already */
	static Object done(Class<?> operation) {
		return Proxy.newProxyInstance(operation.getClassLoader(), new Class<?>[] {operation}, (proxy, method, arguments) -> switch (method.getName()) {
			case "toString" -> "a call that is over";
			case "hashCode" -> System.identityHashCode(proxy);
			case "equals" -> proxy == arguments[0];
			default -> null;
		});
	}
}
