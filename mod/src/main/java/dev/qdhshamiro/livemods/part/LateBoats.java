package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
//? if >=26.1 {
/*import java.lang.reflect.Method;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.boat.BoatModel;
import net.minecraft.client.model.object.boat.RaftModel;

import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.loader.api.FabricLoader;

import dev.qdhshamiro.livemods.engine.gate.Gates;
*///?}
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;

/**
 * BCLib tells the game once, at its own start, how the boats of all mods look. Without that for a boat that comes later the
 * game cannot load its resources and leaves the world.
 */
public final class LateBoats implements SwitchBoard.Part {
	@Override
	public String name() {
		return "boats";
	}

	@Override
	public void started(BitSet gates, String key) throws ReflectiveOperationException {
		//? if >=26.1 {
		/*// one that joins just now does it by itself
		if (!key.equals("main") || !FabricLoader.getInstance().isModLoaded("bclib") || gates.get(Gates.gateOf("bclib"))) return;
		Class<?> type;
		Method normal;
		Method chest;
		try {
			type = Class.forName("org.betterx.bclib.items.boat.BoatTypeOverride");
			Class<?> models = Class.forName("org.betterx.bclib.client.render.BoatModelManager");
			normal = models.getMethod("boatLayer", type);
			chest = models.getMethod("chestBoatLayer", type);
		} catch (ClassNotFoundException | NoSuchMethodException otherVersion) {
			return;
		}
		List<ModelLayerLocation> known = ModelLayers.getKnownLocations().toList();
		for (Object boat : ((Stream<?>) type.getMethod("values").invoke(null)).toList()) {
			boolean raft = type.getField("isRaft").getBoolean(boat);
			ModelLayerLocation layer = (ModelLayerLocation) normal.invoke(null, boat);
			if (!known.contains(layer)) ModelLayerRegistry.registerModelLayer(layer, raft ? RaftModel::createRaftModel : BoatModel::createBoatModel);
			layer = (ModelLayerLocation) chest.invoke(null, boat);
			if (!known.contains(layer)) ModelLayerRegistry.registerModelLayer(layer, raft ? RaftModel::createChestRaftModel : BoatModel::createChestBoatModel);
		}
		*///?}
	}
}
