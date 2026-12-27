package dev.qdhshamiro.livemods.engine.gate;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.util.Annotations;

/** Hooks around calls get their place after all others, so {@link GateExtension} cannot say where they are. */
public final class HookPlaces implements IExtension {
	private final Consumer<IExtension> toTheEnd;

	/** @param toTheEnd gives it the last turn again. Others can come later and need theirs before it */
	public HookPlaces(Consumer<IExtension> toTheEnd) {
		this.toTheEnd = toTheEnd;
	}

	@Override
	public boolean checkActive(MixinEnvironment environment) {
		return true;
	}

	@Override
	public void preApply(ITargetClassContext context) {
		toTheEnd.accept(this);
	}

	@Override
	public void postApply(ITargetClassContext context) {
		ClassNode node = context.getClassNode();
		String target = node.name.replace('/', '.');
		if (!HookRegistry.hasLost(target)) return;
		Map<String, Set<String>> callers = callers(node);
		Set<String> game = new HashSet<>();
		for (MethodNode method : node.methods) {
			if (!method.name.contains("mixinextras$") && Annotations.getVisible(method, MixinMerged.class) == null) game.add(method.name + method.desc);
		}
		HookRegistry.find(target, method -> into(method, callers, game));
	}

	@Override
	public void export(MixinEnvironment env, String name, boolean force, ClassNode classNode) {
	}

	/** @return by each method of the class the others that call it or hand it to somebody */
	private static Map<String, Set<String>> callers(ClassNode node) {
		Map<String, Set<String>> callers = new HashMap<>();
		for (MethodNode method : node.methods) {
			for (AbstractInsnNode insn : method.instructions) {
				if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) {
					callers.computeIfAbsent(call.name + call.desc, key -> new TreeSet<>()).add(method.name + method.desc);
				} else if (insn instanceof InvokeDynamicInsnNode dynamic) {
					for (Object value : dynamic.bsmArgs) {
						if (value instanceof Handle handle && handle.getOwner().equals(node.name)) callers.computeIfAbsent(handle.getName() + handle.getDesc(), key -> new TreeSet<>()).add(method.name + method.desc);
					}
				}
			}
		}
		return callers;
	}

	private static List<String> into(String method, Map<String, Set<String>> callers, Set<String> game) {
		Set<String> into = new TreeSet<>();
		Set<String> seen = new HashSet<>();
		Deque<String> open = new ArrayDeque<>(List.of(method));
		while (!open.isEmpty()) {
			String called = open.poll();
			if (!seen.add(called)) continue;
			for (String caller : callers.getOrDefault(called, Set.of())) {
				if (game.contains(caller)) into.add(caller);
				else open.add(caller);
			}
		}
		return List.copyOf(into);
	}
}
