package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.service.MixinService;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.impl.FabricLoaderImpl;

/**
 * What mods do in the main method, before that creates the game. That is long over, so these hooks run once when their
 * mod joins, before its entrypoints. Some mods set up there what the rest of their code needs.
 */
public final class MissedMain {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String INFO = Type.getInternalName(CallbackInfo.class);
	private static final String ARGS = Type.getDescriptor(String[].class);
	private static final String NEEDS_ONLY_INFO = '(' + Type.getDescriptor(CallbackInfo.class) + ")V";
	private static final String NEEDS_ARGS = '(' + ARGS + Type.getDescriptor(CallbackInfo.class) + ")V";
	private static final List<Hook> MISSED = new ArrayList<>();

	record Hook(MissedStart.Hook name, String type, MethodHandle code) {
		private void run(String[] args) {
			try {
				CallbackInfo info = new CallbackInfo("main", false);
				if (code.type().parameterCount() == 1) code.invokeWithArguments(info);
				else code.invokeWithArguments(args, info);
			} catch (Throwable e) {
				LOG.warn("{} of {} does not work once the game runs", name.name(), name.mod(), e);
				MissedStart.skipped(type, name);
			}
		}
	}

	private MissedMain() {
	}

	/** @param name internal name of a class */
	static boolean isStartOfGame(String name) {
		return FabricLoaderImpl.INSTANCE.getGameProvider().getEntrypoint().replace('.', '/').equals(name);
	}

	/**
	 * @param node   the class that starts the game, with all mixins
	 * @param isHook whether a method with this name and desc is a hook of a new mod
	 * @return the hooks that main calls before it creates the game, and that need nothing from it
	 */
	static List<MethodNode> beforeGame(ClassNode node, Predicate<String> isHook) {
		List<MethodNode> found = new ArrayList<>();
		MethodNode main = Members.method(node, "main", '(' + ARGS + ")V");
		if (main == null) return found;
		int first = -1;
		for (AbstractInsnNode insn : main.instructions) {
			if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW && LateObjects.isThereForGood(type.desc)) return found;
			if (first < 0 && isOwnWork(insn, node, isHook)) first = found.size();
			if (!(insn instanceof MethodInsnNode call) || !call.owner.equals(node.name) || !isHook.test(call.name + call.desc)) continue;
			if (!call.desc.equals(NEEDS_ARGS) && !call.desc.equals(NEEDS_ONLY_INFO)) continue;
			MethodNode hook = Members.method(node, call.name, call.desc);
			if (!found.contains(hook)) found.add(hook);
		}
		// nobody knows where the game begins, and hooks further down can be for its end
		return first < 0 ? found : found.subList(0, first);
	}

	/** Whether main does something itself here, and does not only call one of the hooks. */
	private static boolean isOwnWork(AbstractInsnNode insn, ClassNode node, Predicate<String> isHook) {
		if (insn instanceof MethodInsnNode call) return !call.owner.equals(INFO) && !(call.owner.equals(node.name) && isHook.test(call.name + call.desc));
		if (insn instanceof TypeInsnNode type) return type.getOpcode() == Opcodes.NEW && !type.desc.equals(INFO);
		return insn.getOpcode() == Opcodes.GETSTATIC || insn.getOpcode() == Opcodes.PUTSTATIC;
	}

	static void add(List<Hook> hooks) {
		MISSED.addAll(hooks);
	}

	/** Runs what the mods that are joining have missed. */
	public static void run() {
		if (MISSED.isEmpty()) return;
		List<Hook> hooks = List.copyOf(MISSED);
		MISSED.clear();
		String[] args = FabricLoader.getInstance().getLaunchArguments(false);
		for (Hook hook : hooks) hook.run(args.clone());
	}
}
