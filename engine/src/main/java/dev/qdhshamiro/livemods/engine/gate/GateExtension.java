package dev.qdhshamiro.livemods.engine.gate;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/**
 * Runs right after Mixin has merged all mixins into a class and puts a switch in front of every place where a mod
 * reaches into it.
 */
public final class GateExtension implements IExtension {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static volatile Predicate<String> exempt = modId -> false;

	/** What a class looked like before the mods came. */
	private record Vanilla(Map<String, MethodNode> methods, List<String> interfaces) {
	}

	/** How to switch one method off, or why that is not possible. */
	private record Plan(Kind kind, Hook.Outcome outcome, InsnList whenOff, String note) {
		static Plan gated(Kind kind, InsnList whenOff) {
			return new Plan(kind, Hook.Outcome.GATED, whenOff, "");
		}

		static Plan open(Kind kind, String note) {
			return new Plan(kind, Hook.Outcome.OPEN, null, note);
		}
	}

	private final Map<String, Vanilla> vanilla = new ConcurrentHashMap<>();

	/** Mixin has no way to ask for them. {@link ClassInfo#getAppliedMixins()} is empty for the target class. */
	private final Field mixinsField;

	/** @param exemptMods mods that always stay on: the game, the loader, Fabric API and LiveMods itself */
	public GateExtension(Predicate<String> exemptMods) throws ReflectiveOperationException {
		mixinsField = Class.forName("org.spongepowered.asm.mixin.transformer.TargetClassContext").getDeclaredField("mixins");
		mixinsField.setAccessible(true);
		exempt = exemptMods;
	}

	/** Whether the method can act as if its mod was off. */
	public static boolean hasSwitch(MethodNode method) {
		return GateWriter.gate(method) != null;
	}

	/**
	 * Lets a method of a mod act in one more case as if the mod was off. It has to have a switch.
	 *
	 * @param condition leaves a boolean on the stack that is true then
	 */
	public static void closeAlso(MethodNode method, InsnList condition) {
		GateWriter.guardAlso(method, condition);
	}

	/** Lets a hook run although its mod is off. */
	public static void open(MethodNode hook) {
		GateWriter.unguard(hook);
	}

	@SuppressWarnings("unchecked")
	private Collection<IMixinInfo> mixinsOf(ITargetClassContext context) {
		try {
			return (Collection<IMixinInfo>) mixinsField.get(context);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	static boolean isExempt(String modId) {
		return exempt.test(modId);
	}

	@Override
	public boolean checkActive(MixinEnvironment environment) {
		return true;
	}

	@Override
	public void preApply(ITargetClassContext context) {
		ClassNode node = context.getClassNode();
		GatedRedirectInfo.forget(node); // the last try for this class may have failed half way
		Map<String, MethodNode> methods = new HashMap<>();
		for (MethodNode method : node.methods) methods.put(method.name + method.desc, method);
		vanilla.put(node.name, new Vanilla(methods, List.copyOf(node.interfaces)));
	}

	@Override
	public void postApply(ITargetClassContext context) {
		ClassNode node = context.getClassNode();
		Vanilla before = vanilla.remove(node.name);
		if (before == null) return;

		Map<String, IMixinInfo> mixins = new HashMap<>();
		for (IMixinInfo mixin : mixinsOf(context)) mixins.put(mixin.getClassName(), mixin);

		Map<String, Set<String>> callers = callers(node);
		for (MethodNode method : List.copyOf(node.methods)) {
			IMixinInfo mixin = mixins.get(mixinOf(method.visibleAnnotations));
			if (mixin == null) continue;
			String modId = FabricUtil.getModId(mixin.getConfig());
			if (isExempt(modId)) continue;
			ModOwners.merged(node.name.replace('/', '.'), method.name, method.desc, Gates.gateOf(modId));
			if (isOwn(node, modId)) continue;
			weave(node, before, mixins, mixin, modId, method, callers);
		}
		GatedRedirectInfo.forget(node);
	}

	/**
	 * Some mods write the part of a class that is only for Fabric as a mixin into it, or change a library in their jar. The
	 * mod needs that while it starts, in all its threads, and nobody else calls it while the mod is off.
	 */
	private static boolean isOwn(ClassNode node, String modId) {
		if (node.name.startsWith("net/minecraft/") || node.name.startsWith("com/mojang/")) return false;
		return FabricLoader.getInstance().getModContainer(modId).filter(mod -> brings(mod, node.name + ".class")).isPresent();
	}

	/** Whether the class is in the jar of the mod, or in one inside of it. */
	private static boolean brings(ModContainer mod, String file) {
		return mod.findPath(file).isPresent() || mod.getContainedMods().stream().anyMatch(inner -> brings(inner, file));
	}

	@Override
	public void export(MixinEnvironment env, String name, boolean force, ClassNode classNode) {
	}

	/** @return the methods that call another one of the class, by that */
	private static Map<String, Set<String>> callers(ClassNode node) {
		Map<String, Set<String>> callers = new HashMap<>();
		for (MethodNode method : node.methods) {
			for (AbstractInsnNode insn : method.instructions) {
				if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) callers.computeIfAbsent(call.name + call.desc, key -> new TreeSet<>()).add(method.name + method.desc);
			}
		}
		return callers;
	}

	/** @return the methods of the game that call it, also if other methods of mods are in between */
	private static List<String> into(String signature, Vanilla before, Map<String, Set<String>> callers) {
		Set<String> into = new TreeSet<>();
		Set<String> seen = new HashSet<>();
		Deque<String> open = new ArrayDeque<>(List.of(signature));
		while (!open.isEmpty()) {
			String called = open.poll();
			if (!seen.add(called)) continue;
			for (String caller : callers.getOrDefault(called, Set.of())) {
				if (before.methods.containsKey(caller)) into.add(caller);
				else open.add(caller);
			}
		}
		return List.copyOf(into);
	}

	private static void weave(ClassNode node, Vanilla before, Map<String, IMixinInfo> mixins, IMixinInfo mixin,
			String modId, MethodNode method, Map<String, Set<String>> callers) {
		String signature = method.name + method.desc;
		Plan plan;
		try {
			plan = plan(node, before, mixins, mixin, modId, method);
		} catch (RuntimeException | LinkageError e) {
			LOG.warn("No switch for {} of {} in {}", signature, modId, node.name, e);
			plan = Plan.open(Kind.UNKNOWN, e.toString());
		}
		if (plan == null) return;

		int hook = HookRegistry.nextId();
		if (plan.whenOff != null) GateWriter.guard(method, Gates.gateOf(modId), hook, plan.whenOff);
		else if (plan.outcome == Hook.Outcome.KEPT) GateWriter.guardFailed(method, Gates.gateOf(modId));
		List<String> into = plan.kind == Kind.OVERWRITE ? List.of(signature) : into(signature, before, callers);
		HookRegistry.add(new Hook(hook, modId, mixin.getClassName(), node.name.replace('/', '.'), signature, into, plan.kind, plan.outcome, plan.note));
	}

	/** @return null if the game never calls this method by itself */
	private static Plan plan(ClassNode node, Vanilla before, Map<String, IMixinInfo> mixins, IMixinInfo mixin,
			String modId, MethodNode method) {
		HandlerOrigin origin = HandlerOrigin.of(mixin, method);
		if (origin != null) return planInjector(node, method, origin, modId);
		if (method.instructions.size() == 0) return null;

		MethodNode original = before.methods.get(method.name + method.desc);
		if (original != null && original != method) return planOverwrite(node, mixins, modId, method, original);
		return planOverride(node, before, method);
	}

	private static Plan planInjector(ClassNode node, MethodNode method, HandlerOrigin origin, String modId) {
		Plan plan = planSwitch(node, method, origin);
		if (plan == null || !origin.targetsConstructor() || !Emptied.by(node, method, origin.kind(), field -> isGame(node, field))) return plan;
		if (Taken.isLate(modId)) {
			if (Emptied.keep(node, method, Gates.gateOf(modId), field -> isGame(node, field))) {
				boolean isOfClass = (method.access & Opcodes.ACC_STATIC) != 0;
				return isOfClass ? plan : new Plan(plan.kind, Hook.Outcome.TAKEN, plan.whenOff, "takes something away from the game");
			}
			// the game made what it needs in other objects already, so a mod that is late lets it do so in all of them
			if (plan.whenOff != null) {
				method.instructions = plan.whenOff;
				method.tryCatchBlocks.clear();
				method.localVariables = null;
				return new Plan(plan.kind, Hook.Outcome.GATED, null, "");
			}
		}
		// if the mod is off by now, the game keeps what it has
		return new Plan(plan.kind, Hook.Outcome.STUCK, plan.outcome == Hook.Outcome.KEPT ? GateWriter.returnVoid() : plan.whenOff, "takes something away from the game");
	}

	private static Plan planSwitch(ClassNode node, MethodNode method, HandlerOrigin origin) {
		Kind kind = origin.kind();
		Type[] args = Type.getArgumentTypes(method.desc);
		Type result = Type.getReturnType(method.desc);
		switch (kind) {
			case INJECT, MODIFY_ARGS -> {
				if (result != Type.VOID_TYPE) return Plan.open(kind, "returns a value");
				if (origin.targetsConstructor() && writesAddedField(node, method, new HashSet<>())) {
					return new Plan(kind, Hook.Outcome.KEPT, null, "prepares fields of the mod in a constructor");
				}
				return Plan.gated(kind, GateWriter.returnVoid());
			}
			case MODIFY_CONSTANT, MODIFY_VARIABLE, MODIFY_EXPRESSION_VALUE, MODIFY_RECEIVER, MODIFY_RETURN_VALUE -> {
				if (args.length == 0) return Plan.open(kind, "takes no value");
				boolean instanceOf = kind == Kind.MODIFY_CONSTANT && !result.equals(args[0]) && method.desc.startsWith("(Ljava/lang/Object;Ljava/lang/Class;");
				if (instanceOf) return Plan.gated(kind, GateWriter.returnInstanceOf(method));
				return Plan.gated(kind, GateWriter.returnArgument(method, 0));
			}
			case MODIFY_ARG -> {
				int own = args.length - origin.extras();
				int index = own == 1 ? 0 : origin.value("index", -1);
				for (int i = 0; index < 0 && i < own; i++) {
					if (args[i].equals(result)) index = i;
				}
				if (index < 0 || index >= own || !args[index].equals(result)) return Plan.open(kind, "changed argument not found");
				return Plan.gated(kind, GateWriter.returnArgument(method, index));
			}
			case WRAP_WITH_CONDITION -> {
				return Plan.gated(kind, GateWriter.returnTrue());
			}
			case WRAP_OPERATION, WRAP_METHOD -> {
				for (int i = 0; i < args.length; i++) {
					if (args[i].getSort() == Type.OBJECT && args[i].getInternalName().endsWith("/wrapoperation/Operation")) {
						return Plan.gated(kind, GateWriter.returnOperation(method, i));
					}
				}
				return Plan.open(kind, "original operation not found");
			}
			case REDIRECT -> {
				GatedRedirectInfo redirect = GatedRedirectInfo.find(node, method);
				if (redirect == null) return Plan.open(kind, "applied by another injector");
				if (redirect.problem() != null) return Plan.open(kind, redirect.problem());
				if (redirect.original() == null) return null; // replaced nothing: made for another version, or another mod was first
				return Plan.gated(kind, redirect.original().replay(method, node.name));
			}
			default -> {
				return Plan.open(Kind.UNKNOWN, "unknown injector " + origin.annotation().desc);
			}
		}
	}

	private static Plan planOverwrite(ClassNode node, Map<String, IMixinInfo> mixins, String modId, MethodNode method, MethodNode original) {
		if (original.instructions.size() == 0) return Plan.open(Kind.OVERWRITE, "the original has no code");
		if (isPlaceholder(original)) return null;
		if (!node.methods.contains(original)) {
			original.name = "livemods$original$" + original.name;
			original.access = original.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL)
					| Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;
			original.visibleAnnotations = null;
			original.invisibleAnnotations = null;
			node.methods.add(original);
		}
		boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
		InsnList whenOff = GateWriter.returnCall(method, GatedRedirectInfo.callOpcode(original, isInterface), node.name, original.name, isInterface);
		Set<String> paused = hooksInside(node, mixins, modId, method);
		if (paused.isEmpty()) return Plan.gated(Kind.OVERWRITE, whenOff);
		return new Plan(Kind.OVERWRITE, Hook.Outcome.PARTIAL, whenOff, "also pauses here: " + String.join(", ", paused));
	}

	/**
	 * Some libraries leave a method open that way, and a mixin of the mod fills it in for this version of the game. Its own
	 * code calls it while the mod is still off.
	 */
	private static boolean isPlaceholder(MethodNode method) {
		boolean fails = false;
		for (AbstractInsnNode insn : method.instructions) {
			if (insn instanceof JumpInsnNode || insn instanceof FieldInsnNode || insn.getOpcode() >= Opcodes.IRETURN && insn.getOpcode() <= Opcodes.RETURN) return false;
			if (insn instanceof MethodInsnNode call && !call.name.equals("<init>")) return false;
			fails |= insn.getOpcode() == Opcodes.ATHROW;
		}
		return fails;
	}

	/** Mods that put hooks into the replaced method. The original comes back without them. */
	private static Set<String> hooksInside(ClassNode node, Map<String, IMixinInfo> mixins, String modId, MethodNode method) {
		Set<String> mods = new TreeSet<>();
		for (AbstractInsnNode insn : method.instructions) {
			if (!(insn instanceof MethodInsnNode call) || !call.owner.equals(node.name)) continue;
			MethodNode called = find(node, call.name, call.desc);
			IMixinInfo mixin = called == null ? null : mixins.get(mixinOf(called.visibleAnnotations));
			if (mixin != null) mods.add(FabricUtil.getModId(mixin.getConfig()));
		}
		mods.remove(modId);
		return mods;
	}

	private static Plan planOverride(ClassNode node, Vanilla before, MethodNode method) {
		// a bridge only calls the method with the switch, and Mixin wants it to look the same for every mod that brings it
		if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_BRIDGE)) != 0) return null;
		Plan plan = planOverride(node, before, method, method.desc);
		if (plan != null) return plan;
		for (MethodNode bridge : node.methods) {
			if (!isBridge(bridge, node, method)) continue;
			plan = planOverride(node, before, method, bridge.desc);
			if (plan != null) return plan;
		}
		return null;
	}

	/** Whether Java has made it because the parent knows the method with other types. */
	private static boolean isBridge(MethodNode bridge, ClassNode node, MethodNode method) {
		if ((bridge.access & Opcodes.ACC_BRIDGE) == 0 || !bridge.name.equals(method.name)) return false;
		for (AbstractInsnNode insn : bridge.instructions) {
			if (insn instanceof MethodInsnNode call && call.owner.equals(node.name) && call.name.equals(method.name) && call.desc.equals(method.desc)) return true;
		}
		return false;
	}

	/** @param desc what the parent calls it with */
	private static Plan planOverride(ClassNode node, Vanilla before, MethodNode method, String desc) {
		ClassInfo parent = ClassInfo.forName(node.superName);
		ClassInfo.Method inherited = parent == null ? null
				: parent.findMethodInHierarchy(method.name, desc, ClassInfo.SearchType.ALL_CLASSES, ClassInfo.Traversal.NONE);
		if (inherited != null && !inherited.isAbstract()) {
			return Plan.gated(Kind.OVERRIDE, GateWriter.returnCall(method, Opcodes.INVOKESPECIAL, node.superName, method.name, desc, false));
		}
		// only the interfaces from before the mods, theirs have nothing to fall back to
		for (String name : before.interfaces) {
			ClassInfo.Method standard = defaultMethod(ClassInfo.forName(name), method.name, desc);
			if (standard != null && !standard.isAbstract()) {
				return Plan.gated(Kind.OVERRIDE, GateWriter.returnCall(method, Opcodes.INVOKESPECIAL, name, method.name, desc, true));
			}
		}
		if (inherited == null && hasDefault(parent, method.name, desc)) {
			return Plan.gated(Kind.OVERRIDE, GateWriter.returnCall(method, Opcodes.INVOKESPECIAL, node.superName, method.name, desc, false));
		}
		return inherited == null ? null : Plan.open(Kind.OVERRIDE, "the superclass has no code for it");
	}

	/** Whether the class gets the method from an interface of its own or of a parent. */
	private static boolean hasDefault(ClassInfo type, String name, String desc) {
		for (ClassInfo each = type; each != null; each = each.getSuperClass()) {
			for (String parent : each.getInterfaces()) {
				ClassInfo.Method standard = defaultMethod(ClassInfo.forName(parent), name, desc);
				if (standard != null && !standard.isAbstract()) return true;
			}
		}
		return false;
	}

	private static ClassInfo.Method defaultMethod(ClassInfo type, String name, String desc) {
		if (type == null) return null;
		ClassInfo.Method own = type.findMethod(name, desc, 0);
		if (own != null) return own;
		for (String parent : type.getInterfaces()) {
			ClassInfo.Method inherited = defaultMethod(ClassInfo.forName(parent), name, desc);
			if (inherited != null) return inherited;
		}
		return null;
	}

	private static boolean writesAddedField(ClassNode node, MethodNode method, Set<MethodNode> seen) {
		if (!seen.add(method)) return false;
		List<MethodNode> helpers = new ArrayList<>();
		for (AbstractInsnNode insn : method.instructions) {
			if (insn instanceof FieldInsnNode field && (field.getOpcode() == Opcodes.PUTFIELD || field.getOpcode() == Opcodes.PUTSTATIC)) {
				FieldNode written = find(node, field);
				if (written != null && mixinOf(written.visibleAnnotations) != null) return true;
			} else if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) {
				MethodNode helper = find(node, call.name, call.desc);
				if (helper != null && mixinOf(helper.visibleAnnotations) != null) helpers.add(helper);
			}
		}
		return helpers.stream().anyMatch(helper -> writesAddedField(node, helper, seen));
	}

	private static boolean isGame(ClassNode node, FieldInsnNode insn) {
		FieldNode field = find(node, insn);
		return field != null && mixinOf(field.visibleAnnotations) == null;
	}

	static boolean isMerged(MethodNode method) {
		return mixinOf(method.visibleAnnotations) != null;
	}

	private static FieldNode find(ClassNode node, FieldInsnNode insn) {
		if (!insn.owner.equals(node.name)) return null;
		for (FieldNode field : node.fields) {
			if (field.name.equals(insn.name) && field.desc.equals(insn.desc)) return field;
		}
		return null;
	}

	private static MethodNode find(ClassNode node, String name, String desc) {
		for (MethodNode method : node.methods) {
			if (method.name.equals(name) && method.desc.equals(desc)) return method;
		}
		return null;
	}

	/** Class name of the mixin a member came from, or null for the game's own. */
	private static String mixinOf(List<AnnotationNode> annotations) {
		if (annotations == null) return null;
		String wanted = Type.getDescriptor(MixinMerged.class);
		for (AnnotationNode annotation : annotations) {
			if (annotation.desc.equals(wanted)) return Annotations.getValue(annotation, "mixin");
		}
		return null;
	}
}
