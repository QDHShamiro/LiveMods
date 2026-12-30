package dev.qdhshamiro.livemods.part;

import java.lang.reflect.Method;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
//? if >=1.19.3
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;

import org.objectweb.asm.Type;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/**
 * Some mods give something to every moving picture while the game puts all of them together, and want it back whenever the
 * picture moves. Those that were made without the mod stand still until the game has loaded them again.
 */
public final class MovingPictures implements SwitchBoard.Part {
	private static final Set<String> MAKERS = makers();
	private static int made;
	private static int loading;
	/** By the switch of a mod how often the game had made its pictures when the mod went off. */
	private final Map<Integer, Integer> seen = new HashMap<>();

	/** The game makes one of its big pictures. */
	public static void made() {
		made++;
	}

	/** Whether the pictures have to stand still. */
	public static boolean areOld() {
		return loading > 0;
	}

	@Override
	public String name() {
		return "moving pictures";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		if (!on) {
			gates.stream().forEach(gate -> seen.put(gate, made));
			return;
		}
		if (gates.stream().noneMatch(gate -> !Integer.valueOf(made).equals(seen.get(gate)) && takesPart(Gates.nameOf(gate)))) return;
		Minecraft client = Minecraft.getInstance();
		loading++;
		ResourcePart.load(client).whenCompleteAsync((nothing, problem) -> loading--, client);
	}

	private static boolean takesPart(String mod) {
		for (Hook hook : HookRegistry.of(mod)) {
			if (hook.target().equals(TextureAtlas.class.getName()) && hook.into().stream().anyMatch(MAKERS::contains)) return true;
		}
		return false;
	}

	/** The names are different in each version. */
	private static Set<String> makers() {
		Set<String> makers = new HashSet<>();
		for (Method method : TextureAtlas.class.getDeclaredMethods()) {
			if (method.getReturnType() != void.class || method.getParameterCount() != 1) continue;
			//? if >=1.19.3 {
			if (method.getParameterTypes()[0] != SpriteLoader.Preparations.class) continue;
			//?} else {
			/*if (method.getParameterTypes()[0] != TextureAtlas.Preparations.class) continue;
			*///?}
			makers.add(method.getName() + Type.getMethodDescriptor(method));
		}
		return makers;
	}
}
