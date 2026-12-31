package dev.qdhshamiro.livemods.part;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.BitSet;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import net.fabricmc.loader.api.FabricLoader;

/**
 * owo adds its own kinds of text while the game collects them at its start. Without them it cannot read its language files
 * and those of the mods that use it, so it gets the collection as soon as it is there.
 */
public final class TextKinds extends LatePart {
	private static final Logger LOG = LoggerFactory.getLogger("livemods");
	private static final String OWO = "io.wispforest.owo.text.CustomTextRegistry";
	/** Null in versions of the game that do not need this. */
	private static volatile Object known;

	public static void keep(Object kinds) {
		known = kinds;
	}

	@Override
	public String name() {
		return "texts";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		if (known == null || !FabricLoader.getInstance().isModLoaded("owo") || !mods.get(Gates.gateOf("owo"))) return;
		try {
			Method inject = Stream.of(Class.forName(OWO).getMethods()).filter(method -> method.getName().equals("inject") && method.getParameterCount() == 1).findFirst().orElse(null);
			if (inject != null) inject.invoke(null, known);
		} catch (ClassNotFoundException | IllegalAccessException | IllegalArgumentException otherVersion) {
			LOG.warn("This version of owo adds its kinds of text in another way", otherVersion);
		} catch (InvocationTargetException e) {
			LOG.warn("owo cannot add its kinds of text", e.getCause());
		}
	}
}
