package dev.qdhshamiro.livemods.engine.boost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A {@code switch} over the class of an object. The Java of the tiny game is too old to write one, so it is built here. */
class TypeSwitchTest {
	/** Java knows it here, the engine is told it is one of the added ones. */
	interface Marked {
	}

	@Test
	void asksForAnAddedInterface() throws Throwable {
		World world = new World();
		Shape shape;
		try (InputStream code = TypeSwitchTest.class.getResourceAsStream("TypeSwitchTest.class")) {
			shape = new Shape(TypeSwitchTest.class, code.readAllBytes());
		}
		shape.interfaces.add(Type.getInternalName(Marked.class));
		world.put(shape);

		ClassNode sorter = sorter();
		assertTrue(new CodeChanger(world, new Members(), sorter, CodeChanger.Place.NEW, sorter.name).change(sorter.methods.get(0)));
		MethodHandle sort = load(sorter);

		Marked marked = new Marked() {
		};
		assertEquals(0, (int) sort.invoke(marked, 0));
		assertEquals(1, (int) sort.invoke("text", 0));
		assertEquals(2, (int) sort.invoke(1, 0));
		assertEquals(-1, (int) sort.invoke(null, 0));
		assertEquals(2, (int) sort.invoke(marked, 1));
	}

	/** {@code static int sort(Object thing, int from)} like the start of {@code case Marked m -> ...; case String s -> ...}. */
	private static ClassNode sorter() {
		ClassNode node = new ClassNode();
		node.visit(Opcodes.V17, Opcodes.ACC_FINAL, "dev/qdhshamiro/livemods/engine/boost/Sorter", null, "java/lang/Object", null);
		MethodNode sort = new MethodNode(Opcodes.ACC_STATIC, "sort", "(Ljava/lang/Object;I)I", null, null);
		Handle switches = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/runtime/SwitchBootstraps", "typeSwitch",
				"(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;", false);
		sort.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
		sort.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
		sort.instructions.add(new InvokeDynamicInsnNode("typeSwitch", sort.desc, switches, Type.getType(Marked.class), Type.getType(String.class)));
		sort.instructions.add(new InsnNode(Opcodes.IRETURN));
		sort.maxStack = 2;
		sort.maxLocals = 2;
		node.methods.add(sort);
		return node;
	}

	private static MethodHandle load(ClassNode node) throws ReflectiveOperationException {
		ClassWriter writer = new ClassWriter(0);
		node.accept(writer);
		MethodHandles.Lookup loaded = MethodHandles.lookup().defineHiddenClass(writer.toByteArray(), true);
		return loaded.findStatic(loaded.lookupClass(), "sort", MethodType.methodType(int.class, Object.class, int.class));
	}
}
