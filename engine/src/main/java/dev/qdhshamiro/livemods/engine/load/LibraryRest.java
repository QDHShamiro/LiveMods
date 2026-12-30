package dev.qdhshamiro.livemods.engine.load;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashSet;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Some libraries start the mods that use them and then go through what those have brought. This is only that last part of
 * the method, because the first one must not happen twice.
 */
public final class LibraryRest {
	private static final String METHOD = "rest";
	private static final String NOTHING = "()V";

	private LibraryRest() {
	}

	/**
	 * @param method of the library, without arguments
	 * @return the part after the mods have started
	 * @throws NoSuchMethodException if it does not start mods or if the part needs something from before
	 */
	public static MethodHandle of(Class<?> library, String method) throws IOException, ReflectiveOperationException {
		ClassNode node = read(library);
		for (MethodNode each : node.methods) {
			if (!each.name.equals(method) || !each.desc.equals(NOTHING)) continue;
			InsnList rest = rest(each);
			if (rest != null && each.tryCatchBlocks.isEmpty() && standsAlone(rest)) return define(library, node, rest);
		}
		throw new NoSuchMethodException("The rest of " + library.getName() + "." + method);
	}

	private static ClassNode read(Class<?> library) throws IOException {
		String file = Type.getInternalName(library) + ".class";
		try (InputStream code = library.getClassLoader().getResourceAsStream(file)) {
			if (code == null) throw new FileNotFoundException(file);
			ClassNode node = new ClassNode();
			new ClassReader(code.readAllBytes()).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			return node;
		}
	}

	/** @return takes the code out of the method, null if it starts no mods */
	private static InsnList rest(MethodNode method) {
		MethodInsnNode end = null;
		for (AbstractInsnNode code : method.instructions) {
			MethodInsnNode call = LibraryCall.end(code);
			if (call != null) end = call;
		}
		if (end == null) return null;
		InsnList rest = new InsnList();
		while (end.getNext() != null) {
			AbstractInsnNode code = end.getNext();
			method.instructions.remove(code);
			rest.add(code);
		}
		return rest;
	}

	/** Whether it goes straight on to its end and only uses what it has made itself. */
	private static boolean standsAlone(InsnList code) {
		Set<Integer> made = new HashSet<>();
		for (AbstractInsnNode each : code) {
			if (each instanceof JumpInsnNode || each instanceof TableSwitchInsnNode || each instanceof LookupSwitchInsnNode) return false;
			if (!(each instanceof VarInsnNode local)) continue;
			if (local.getOpcode() >= Opcodes.ISTORE && local.getOpcode() <= Opcodes.ASTORE) made.add(local.var);
			else if (!made.contains(local.var)) return false;
		}
		return true;
	}

	private static MethodHandle define(Class<?> library, ClassNode node, InsnList code) throws ReflectiveOperationException {
		ClassWriter type = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		type.visit(node.version, Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC, node.name + "$LiveMods", null, "java/lang/Object", null);
		MethodNode method = new MethodNode(Opcodes.ACC_STATIC, METHOD, NOTHING, null, null);
		method.instructions = code;
		method.accept(type);
		MethodHandles.Lookup hidden = MethodHandles.privateLookupIn(library, MethodHandles.lookup()).defineHiddenClass(type.toByteArray(), true, MethodHandles.Lookup.ClassOption.NESTMATE);
		return hidden.findStatic(hidden.lookupClass(), METHOD, MethodType.methodType(void.class));
	}
}
