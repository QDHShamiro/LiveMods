package dev.qdhshamiro.livemods.part;

import java.lang.reflect.Field;
import java.util.BitSet;
import java.util.Map;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;

/** WorldWeaver remembers for good that a mod is missing. Those that were asked for and join later would not find their own files. */
public final class WorldWeaver implements SwitchBoard.Part {
	private static final String ID = "wover";

	@Override
	public String name() {
		return "worldweaver";
	}

	@Override
	public void starting(BitSet gates) throws ReflectiveOperationException {
		// a new one has not asked for anybody, and none of its classes may be loaded yet
		if (!FabricLoader.getInstance().isModLoaded(ID) || gates.get(Gates.gateOf(ID))) return;
		Field cache;
		Field file;
		try {
			Class<?> core = Class.forName("org.betterx.wover.core.api.ModCore");
			cache = core.getDeclaredField("cache");
			file = core.getField("modContainer");
		} catch (ClassNotFoundException | NoSuchFieldException otherVersion) {
			return;
		}
		cache.setAccessible(true);
		file.setAccessible(true);
		for (Map.Entry<?, ?> known : ((Map<?, ?>) cache.get(null)).entrySet()) {
			String id = (String) known.getKey();
			ModContainer mod = FabricLoader.getInstance().getModContainer(id).orElse(null);
			if (mod != null && gates.get(Gates.gateOf(id))) file.set(known.getValue(), mod);
		}
	}
}
