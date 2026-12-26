package dev.qdhshamiro.livemods.engine.boost;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.List;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/** Changes the classes that are loaded from now on, so that they find what was added to those that were there before. */
final class LateClasses implements ClassFileTransformer {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");

	private final ClassLoader game = LateClasses.class.getClassLoader();

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] code) {
		if (type != null || name == null || loader != game) return null;
		try {
			ClassReader reader = new ClassReader(code);
			return change(World.upcoming(), new Members(), reader, Mentions.in(reader));
		} catch (NotLiveException | RuntimeException | LinkageError e) {
			LOG.error("{} does not see what was added to the game", name, e);
			return null;
		}
	}

	/** @return null if the class can stay as it is */
	static byte[] change(World world, Members members, ClassReader reader, Mentions mentions) throws NotLiveException {
		if (!world.concerns(mentions)) return null;
		ClassNode node = Reshaper.read(reader, 0);
		boolean changed = false;
		if (world.isDuck(node.name)) changed = copyDefaults(node);
		boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
		CodeChanger changer = new CodeChanger(world, members, node, CodeChanger.Place.NEW, node.name);
		for (MethodNode method : List.copyOf(node.methods)) changed |= changer.change(method);
		if (!changed) return null;
		for (MethodNode bridge : changer.bridges()) {
			if (isInterface) bridge.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC;
			node.methods.add(bridge);
		}
		if ((node.version & 0xFFFF) < Opcodes.V1_8) return Reshaper.write(node); // too old for links
		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	/** Java cannot run the default methods of an interface for an object that does not have the interface. */
	private static boolean copyDefaults(ClassNode node) {
		boolean any = false;
		for (MethodNode method : List.copyOf(node.methods)) {
			if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
			MethodNode copy = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, Links.DEFAULT + method.name,
					"(Ljava/lang/Object;" + method.desc.substring(1), null, method.exceptions.toArray(String[]::new));
			method.instructions.accept(copy);
			for (var block : method.tryCatchBlocks) block.accept(copy);
			copy.maxLocals = method.maxLocals;
			copy.maxStack = method.maxStack;
			node.methods.add(copy);
			any = true;
		}
		return any;
	}
}
