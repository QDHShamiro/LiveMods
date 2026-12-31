package dev.qdhshamiro.livemods.engine.boost;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/** Changes the classes that are loaded from now on, so that they find what was added to those that were there before. */
final class LateClasses implements ClassFileTransformer {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");

	/** The name Mixin gives to its copy of a class that a mixin has inside: the changed class, its own name, a number. */
	private static final Pattern COPY = Pattern.compile("(.+)\\$[^$]+\\$[0-9a-f]{32}");

	/** By internal name the code of the classes that had to change, as their mod and the mixins have made it. */
	private static final Map<String, byte[]> BEFORE = new ConcurrentHashMap<>();

	private final ClassLoader game = LateClasses.class.getClassLoader();

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] code) {
		if (type != null || name == null || loader != game) return null;
		try {
			ClassReader reader = new ClassReader(code);
			byte[] changed = change(World.upcoming(), new Members(), reader, Mentions.in(reader));
			if (changed != null) BEFORE.put(name, code);
			return changed;
		} catch (NotLiveException | RuntimeException | LinkageError e) {
			LOG.error("{} does not see what was added to the game", name, e);
			return null;
		}
	}

	/**
	 * The mixins of the next mod look for the calls that its author has seen, not for links.
	 *
	 * @param loaded the code the class runs with
	 * @return the code to put them into
	 */
	static byte[] before(String name, byte[] loaded) {
		byte[] before = BEFORE.get(name);
		// what is new in the loaded one would be missing
		return before != null && members(before).equals(members(loaded)) ? before : loaded;
	}

	private static Set<String> members(byte[] code) {
		Set<String> members = new HashSet<>();
		ClassNode node = Reshaper.read(code, ClassReader.SKIP_CODE);
		for (FieldNode field : node.fields) members.add(field.access + " " + field.name + field.desc);
		for (MethodNode method : node.methods) members.add(method.access + " " + method.name + method.desc);
		return members;
	}

	/** @return for a copy that Mixin has made the class it belongs to, otherwise null */
	static String copiedFor(String name) {
		Matcher copy = COPY.matcher(name);
		return copy.matches() ? copy.group(1) : null;
	}

	/** @return null if the class can stay as it is */
	static byte[] change(World world, Members members, ClassReader reader, Mentions mentions) throws NotLiveException {
		String target = copiedFor(reader.getClassName());
		boolean isLate = target != null && world.shape(target) != null;
		if (!isLate && !world.concerns(mentions)) return null;
		ClassNode node = Reshaper.read(reader, 0);
		boolean changed = false;
		if (isLate) changed = openToTarget(node);
		if (world.isDuck(node.name)) changed |= copyDefaults(node);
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

	/**
	 * For Java the copy and its class are one only if the class says so at its start. Without that, neither may use what
	 * is private in the other.
	 */
	private static boolean openToTarget(ClassNode node) {
		for (FieldNode field : node.fields) field.access &= ~Opcodes.ACC_PRIVATE;
		for (MethodNode method : node.methods) method.access &= ~Opcodes.ACC_PRIVATE;
		return true;
	}

	/** Java cannot run the default methods of an interface for an object that does not have the interface. */
	private static boolean copyDefaults(ClassNode node) {
		List<MethodNode> copies = defaults(node);
		node.methods.addAll(copies);
		return !copies.isEmpty();
	}

	/** @return the default methods of an interface as static methods that take any object */
	static List<MethodNode> defaults(ClassNode node) {
		List<MethodNode> copies = new ArrayList<>();
		for (MethodNode method : node.methods) {
			if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
			// it came into the game after another mod and has them already
			if (Members.method(node, Links.DEFAULT + method.name, "(Ljava/lang/Object;" + method.desc.substring(1)) != null) continue;
			MethodNode copy = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, Links.DEFAULT + method.name,
					"(Ljava/lang/Object;" + method.desc.substring(1), null, method.exceptions.toArray(String[]::new));
			method.instructions.accept(copy);
			for (var block : method.tryCatchBlocks) block.accept(copy);
			copy.maxLocals = method.maxLocals;
			copy.maxStack = method.maxStack;
			copies.add(copy);
		}
		return copies;
	}
}
