package dev.qdhshamiro.livemods.engine.gate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.injection.InjectionPoint;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.code.Injector;
import org.spongepowered.asm.mixin.injection.code.InjectorTarget;
import org.spongepowered.asm.mixin.injection.invoke.RedirectInjector;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo.AnnotationType;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo.HandlerPrefix;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo.InjectorOrder;
import org.spongepowered.asm.mixin.injection.struct.InjectionNodes.InjectionNode;
import org.spongepowered.asm.mixin.injection.struct.RedirectInjectionInfo;
import org.spongepowered.asm.mixin.injection.struct.Target;
import org.spongepowered.asm.mixin.injection.throwables.InjectionError;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;
import org.spongepowered.asm.service.MixinService;

/**
 * Mixin's own redirect, which also remembers what it replaced. Afterwards that is gone from the class, and a
 * switched off redirect has to do exactly that instead.
 */
@AnnotationType(Redirect.class)
@HandlerPrefix("redirect")
@InjectorOrder(InjectorOrder.REDIRECT)
public final class GatedRedirectInfo extends RedirectInjectionInfo {
	/** MixinExtras redirects to a bridge first when the handler has extra parameters. */
	private static final Pattern BRIDGE = Pattern.compile("\\$mixinextras\\$bridge\\$\\d+$");
	private static final String LATE = "livemods$late";
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final Map<String, List<GatedRedirectInfo>> BY_CLASS = new ConcurrentHashMap<>();

	/** Calls of the handler, grouped by what they replaced. */
	private final Map<RedirectTarget, List<MethodInsnNode>> calls = new LinkedHashMap<>();
	private RedirectTarget original;
	private String problem;
	/** Whether another mod has the place. */
	private boolean isTaken;

	public GatedRedirectInfo(MixinTargetContext mixin, MethodNode method, AnnotationNode annotation) {
		super(mixin, method, annotation);
		BY_CLASS.computeIfAbsent(classNode.name, key -> new CopyOnWriteArrayList<>()).add(this);
	}

	/** Handlers of one mixin may share a name, only their parameters differ then. */
	static GatedRedirectInfo find(ClassNode owner, MethodNode handler) {
		String name = withoutBridge(handler.name);
		List<GatedRedirectInfo> sameName = BY_CLASS.getOrDefault(owner.name, List.of()).stream()
				.filter(info -> withoutBridge(info.method.name).equals(name)).toList();
		for (GatedRedirectInfo info : sameName) {
			if (info.method.desc.equals(handler.desc)) return info;
		}
		return sameName.size() == 1 ? sameName.get(0) : null;
	}

	static void forget(ClassNode owner) {
		BY_CLASS.remove(owner.name);
	}

	private static String withoutBridge(String name) {
		return BRIDGE.matcher(name).replaceFirst("");
	}

	/** What the handler has to do when it is off, null if it replaced nothing. */
	RedirectTarget original() {
		return original;
	}

	/** Why nobody knows what the handler replaced, otherwise null. */
	String problem() {
		return problem;
	}

	/** MixinExtras applies some redirects node by node without calling {@link #inject()}, so the injector is the place to look. */
	@Override
	protected Injector parseInjector(AnnotationNode annotation) {
		return new RedirectInjector(this) {
			@Override
			protected void addTargetNode(InjectorTarget target, List<InjectionNode> found, AbstractInsnNode insn, Set<InjectionPoint> points) {
				boolean isLate = Taken.isLate(FabricUtil.getModId(mixin.getMixin().getConfig()));
				InjectionNode node = target.getInjectionNode(insn);
				// the hook of a mod that runs already stays where it is
				if (node != null && !isLate && node.hasDecoration(LATE)) node.decorate("redirector", null);
				int before = found.size();
				super.addTargetNode(target, found, insn, points);
				boolean isFree = found.size() > before;
				isTaken |= !isFree;
				if (isLate && isFree) target.getInjectionNode(insn).decorate(LATE, true);
			}

			@Override
			protected boolean preInject(InjectionNode node) {
				boolean isMine = super.preInject(node);
				isTaken |= !isMine;
				return isMine;
			}

			@Override
			protected void inject(Target target, InjectionNode node) {
				RedirectTarget replaced = null;
				try {
					replaced = RedirectTarget.read(target, node, method);
				} catch (RuntimeException e) {
					problem = e.toString();
				}
				Set<MethodInsnNode> before = new HashSet<>(findCalls(target));
				super.inject(target, node);
				List<MethodInsnNode> added = findCalls(target);
				added.removeAll(before);
				if (replaced == null) {
					if (!added.isEmpty()) problem = "the replaced instruction could not be read";
				} else {
					calls.computeIfAbsent(replaced, key -> new ArrayList<>()).addAll(added);
				}
			}
		};
	}

	@Override
	public void postInject() {
		finish();
		try {
			super.postInject();
		} catch (InjectionError e) {
			String modId = FabricUtil.getModId(mixin.getMixin().getConfig());
			if (!isTaken || !Taken.isLate(modId)) throw e;
			LOG.warn("{} of {} does nothing in {}, another mod has changed the same place", method.name, modId, classNode.name);
		}
	}

	private void finish() {
		if (calls.isEmpty() || problem != null) return;
		List<RedirectTarget> originals = List.copyOf(calls.keySet());
		if (originals.size() > 1) {
			HandlerOrigin origin = HandlerOrigin.of(mixin.getMixin(), method);
			if (origin == null || origin.extras() > 0) {
				problem = "one handler with extra parameters replaces different instructions";
				return;
			}
			String modId = FabricUtil.getModId(mixin.getMixin().getConfig());
			if (!GateExtension.isExempt(modId)) {
				for (int i = 1; i < originals.size(); i++) addDispatcher(modId, i, originals.get(i));
			}
		}
		original = originals.get(0);
	}

	/**
	 * One handler stands in for different originals. The first is handled by the handler itself, the calls for every
	 * other one go through a method that knows what to do for them.
	 */
	private void addDispatcher(String modId, int index, RedirectTarget original) {
		String name = "livemods$redirect" + index + "$" + method.name;
		boolean isInterface = (classNode.access & Opcodes.ACC_INTERFACE) != 0;
		MethodNode dispatcher = addMethod(method.access, name, method.desc);
		dispatcher.instructions.add(GateWriter.returnCall(dispatcher, callOpcode(method, isInterface), classNode.name, method.name, isInterface));
		int hook = HookRegistry.nextId();
		GateWriter.guard(dispatcher, Gates.gateOf(modId), hook, original.replay(dispatcher, classNode.name));
		HookRegistry.add(new Hook(hook, modId, mixin.getMixin().getClassName(), classNode.name.replace('/', '.'), name + method.desc,
				List.of(), Kind.REDIRECT, Hook.Outcome.GATED, ""));
		for (MethodInsnNode call : calls.get(original)) call.name = name;
	}

	static int callOpcode(MethodNode method, boolean isInterface) {
		if ((method.access & Opcodes.ACC_STATIC) != 0) return Opcodes.INVOKESTATIC;
		if ((method.access & Opcodes.ACC_PRIVATE) != 0) return Opcodes.INVOKESPECIAL;
		return isInterface ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
	}

	private List<MethodInsnNode> findCalls(Target target) {
		List<MethodInsnNode> found = new ArrayList<>();
		for (AbstractInsnNode insn : target.insns) {
			if (insn instanceof MethodInsnNode call && call.name.equals(method.name) && call.desc.equals(method.desc)
					&& call.owner.equals(classNode.name)) {
				found.add(call);
			}
		}
		return found;
	}
}
