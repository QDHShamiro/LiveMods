package dev.qdhshamiro.livemods.engine.boost;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Where a constructor puts something that it gets. Hooks that run later for an object find it there.
 *
 * @param owner internal name of the class that has the field or got it from a parent
 * @param name  null if there is no field and {@link LateObjects#given} knows it instead
 */
record KeptField(String owner, String name, String desc) {
	private static final String CALLBACK = Type.getDescriptor(CallbackInfo.class);

	/**
	 * @param type with its code
	 * @param hook desc of a hook in a constructor
	 * @return for each of its arguments the field, or null if there is none
	 */
	static List<KeptField> of(ClassNode type, String hook) {
		Type[] wanted = Type.getArgumentTypes(hook);
		List<KeptField> fields = new ArrayList<>(Collections.nCopies(wanted.length, null));
		int callback = List.of(wanted).indexOf(Type.getType(CALLBACK));
		if (callback >= 0) {
			// what comes after it are single arguments of the constructor
			for (int i = callback + 1; i < wanted.length; i++) fields.set(i, findOnly(type, wanted[i]));
			hook = Type.getMethodDescriptor(Type.VOID_TYPE, Arrays.copyOf(wanted, callback));
		}
		MethodNode constructor = Members.method(type, "<init>", hook);
		if (constructor != null) {
			int slot = 1;
			int index = 0;
			for (Type argument : Type.getArgumentTypes(constructor.desc)) {
				KeptField field = find(type, constructor, slot, argument);
				if (field == null && LateObjects.isGiven(type.name, argument)) field = new KeptField(type.name, null, argument.getDescriptor());
				fields.set(index++, field);
				slot += argument.getSize();
			}
		}
		return fields;
	}

	/** @return null if a constructor gets none or several of this type, or if they keep it in different places */
	private static KeptField findOnly(ClassNode type, Type wanted) {
		KeptField found = null;
		for (MethodNode constructor : type.methods) {
			if (!constructor.name.equals("<init>")) continue;
			int slot = 1;
			int only = 0;
			for (Type argument : Type.getArgumentTypes(constructor.desc)) {
				if (argument.equals(wanted)) {
					if (only != 0) return null;
					only = slot;
				}
				slot += argument.getSize();
			}
			KeptField field = only == 0 ? null : find(type, constructor, only, wanted);
			if (field == null || found != null && !found.equals(field)) return null;
			found = field;
		}
		return found;
	}

	private static KeptField find(ClassNode type, MethodNode constructor, int slot, Type argument) {
		for (AbstractInsnNode insn : constructor.instructions) {
			if (insn instanceof VarInsnNode local && local.var == slot) {
				if (local.getOpcode() != argument.getOpcode(Opcodes.ILOAD)) return null; // it is something else from here on
				if (next(insn) instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(type.name) && field.desc.equals(argument.getDescriptor())) {
					return new KeptField(type.name, field.name, field.desc);
				}
			} else if (insn instanceof MethodInsnNode call && call.name.equals("<init>") && CodeChanger.isStartOfParent(constructor, call)) {
				KeptField field = findInParent(call, slot, argument);
				if (field != null) return field;
			}
		}
		return null;
	}

	/** @param call the {@code super(...)} or {@code this(...)} of the constructor */
	private static KeptField findInParent(MethodInsnNode call, int slot, Type argument) {
		Type[] arguments = Type.getArgumentTypes(call.desc);
		int there = Type.getArgumentsAndReturnSizes(call.desc) >> 2;
		AbstractInsnNode insn = call;
		for (int i = arguments.length - 1; i >= 0; i--) {
			do {
				insn = insn.getPrevious();
			} while (insn != null && insn.getOpcode() < 0);
			there -= arguments[i].getSize();
			// everything else than a value that is ready takes more than one step
			if (!(insn instanceof VarInsnNode) && !isConstant(insn)) return null;
			if (!(insn instanceof VarInsnNode local) || local.var != slot || !arguments[i].equals(argument)) continue;
			try {
				ClassNode parent = Reshaper.read(Members.code(call.owner), ClassReader.SKIP_DEBUG);
				MethodNode constructor = Members.method(parent, "<init>", call.desc);
				return constructor == null ? null : find(parent, constructor, there, argument);
			} catch (NotLiveException e) {
				return null;
			}
		}
		return null;
	}

	private static boolean isConstant(AbstractInsnNode insn) {
		return insn != null && (insn.getOpcode() >= Opcodes.ACONST_NULL && insn.getOpcode() <= Opcodes.LDC || insn.getOpcode() == Opcodes.GETSTATIC);
	}

	private static AbstractInsnNode next(AbstractInsnNode insn) {
		do {
			insn = insn.getNext();
		} while (insn != null && insn.getOpcode() < 0);
		return insn;
	}

	/** Gets the value for an object. */
	interface Reader {
		Object read(Object object) throws ReflectiveOperationException;
	}

	Reader open(Class<?> type) throws ReflectiveOperationException {
		return name == null ? object -> LateObjects.givenTo(owner, desc) : field(type)::get;
	}

	private Field field(Class<?> type) throws ReflectiveOperationException {
		Class<?> parent = type;
		while (!parent.getName().equals(owner.replace('/', '.'))) parent = parent.getSuperclass();
		for (; parent != null; parent = parent.getSuperclass()) {
			for (Field field : parent.getDeclaredFields()) {
				if (!field.getName().equals(name) || !Type.getDescriptor(field.getType()).equals(desc)) continue;
				if (parent.getName().startsWith("java.")) Boost.open(parent); // every enum keeps its name in there
				field.setAccessible(true);
				return field;
			}
		}
		throw new NoSuchFieldException(owner + '.' + name);
	}
}
