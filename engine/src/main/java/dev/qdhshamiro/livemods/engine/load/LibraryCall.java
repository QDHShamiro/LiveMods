package dev.qdhshamiro.livemods.engine.load;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.metadata.EntrypointMetadata;

/**
 * Some libraries start the mods that use them, but only while they start themselves. A mod that comes later has missed it,
 * so the same call is made for it again.
 *
 * @param key  under which mods name what the library should start
 * @param type of what the library starts
 * @param body what the library does with each of them
 * @param isWhole whether it wants to know the mod, too
 */
record LibraryCall(String key, Class<?> type, MethodHandle body, boolean isWhole) {
	private static final String LOADER = Type.getInternalName(FabricLoader.class);
	private static final String EACH = "forEach";

	void start(EntrypointContainer<?> entry) throws Throwable {
		body.invoke(isWhole ? entry : entry.getEntrypoint());
	}

	/**
	 * @param key    under which the library names its own start
	 * @param method with which it starts
	 */
	static List<LibraryCall> of(ModContainerImpl library, String key, String method) throws IOException, ReflectiveOperationException {
		List<LibraryCall> calls = new ArrayList<>();
		for (EntrypointMetadata start : library.getMetadata().getEntrypoints(key)) {
			Path file = library.findPath(start.getValue().replace('.', '/') + ".class").orElse(null);
			if (file == null) continue; // a field or a method, libraries do not start like that
			ClassNode type = new ClassNode();
			new ClassReader(Files.readAllBytes(file)).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			for (MethodNode each : type.methods) {
				if (!each.name.equals(method)) continue;
				for (AbstractInsnNode code : each.instructions) {
					MethodInsnNode call = end(code);
					if (call != null) add(call, calls);
				}
			}
		}
		return calls;
	}

	/** @return the call that starts the mods if the library asks for them here, or null */
	static MethodInsnNode end(AbstractInsnNode code) {
		if (!(code instanceof MethodInsnNode call) || !call.owner.equals(LOADER)) return null;
		if (call.name.equals("invokeEntrypoints")) return call;
		if (!asksForAll(call) || !(call.getNext() instanceof InvokeDynamicInsnNode made)) return null;
		return made.getNext() instanceof MethodInsnNode each && each.name.equals(EACH) ? each : null;
	}

	private static boolean asksForAll(AbstractInsnNode code) {
		return code instanceof MethodInsnNode call && (call.name.equals("getEntrypointContainers") || call.name.equals("getEntrypoints")) && Type.getArgumentTypes(call.desc).length == 2;
	}

	/** Leaves out calls that need something from the start of the library. */
	private static void add(MethodInsnNode call, List<LibraryCall> calls) throws ReflectiveOperationException {
		if (!(call.getPrevious() instanceof InvokeDynamicInsnNode made) || !made.desc.startsWith("()") || !(made.bsmArgs[1] instanceof Handle body)) return;
		boolean isLoop = call.name.equals(EACH);
		AbstractInsnNode asks = isLoop ? made.getPrevious() : made;
		if (!(asks.getPrevious() instanceof LdcInsnNode type) || !(type.cst instanceof Type of)) return;
		if (!(type.getPrevious() instanceof LdcInsnNode key) || !(key.cst instanceof String name)) return;
		ClassLoader game = FabricLauncherBase.getLauncher().getTargetClassLoader();
		Class<?> owner = Class.forName(body.getOwner().replace('/', '.'), true, game);
		MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
		MethodType takes = MethodType.fromMethodDescriptorString(body.getDesc(), game);
		calls.add(new LibraryCall(name, Class.forName(of.getClassName(), true, game),
				body.getTag() == Opcodes.H_INVOKESTATIC ? lookup.findStatic(owner, body.getName(), takes) : lookup.findVirtual(owner, body.getName(), takes), isLoop && ((MethodInsnNode) asks).name.equals("getEntrypointContainers")));
	}
}
