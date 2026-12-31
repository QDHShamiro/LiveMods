package dev.qdhshamiro.livemods.part;

//? if >=1.20.5 {
import java.util.BitSet;

import net.minecraft.client.Minecraft;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.DataItem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.mixin.EntityAccess;
import dev.qdhshamiro.livemods.mixin.EntityDataAccess;
import dev.qdhshamiro.livemods.mixin.EntityDataBuilderAccess;

/**
 * Mods give animals and players values of their own that the game sends to everybody. It makes room for them when it
 * creates such an entity, so those that are there already get more room as soon as the mod is on.
 */
public final class EntityData implements SwitchBoard.Part {
	private static final Logger LOG = LogUtils.getLogger();
	private static volatile boolean hasGaps;

	@Override
	public String name() {
		return "entities";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		if (!on) return;
		Minecraft client = Minecraft.getInstance();
		MinecraftServer server = client.getSingleplayerServer();
		if (client.level != null) client.level.entitiesForRendering().forEach(EntityData::makeRoom);
		if (server == null) return;
		MissedStart.tellLater(server, () -> {
			for (ServerLevel level : server.getAllLevels()) level.getAllEntities().forEach(EntityData::makeRoom);
		});
	}

	private static void makeRoom(Entity entity) {
		EntityDataAccess data = (EntityDataAccess) entity.getEntityData();
		DataItem<?>[] old = data.livemods$items();
		try {
			SynchedEntityData.Builder builder = new SynchedEntityData.Builder(entity);
			DataItem<?>[] next = ((EntityDataBuilderAccess) builder).livemods$items();
			if (next.length <= old.length) return;
			((EntityAccess) entity).livemods$define(builder);
			System.arraycopy(old, 0, next, 0, old.length);
			hasGaps = true;
			fillGaps(next);
			data.livemods$setItems(next);
		} catch (RuntimeException e) {
			LOG.error("{} does not get the values of a new mod", entity, e);
		}
	}

	/** A kind of entity has got a value although others that are based on it had theirs already. Those have numbers now that nobody uses. */
	public static void hasGaps() {
		hasGaps = true;
	}

	public static void fillGaps(DataItem<?>[] items) {
		if (!hasGaps) return;
		for (int i = 0; i < items.length; i++) {
			if (items[i] == null) items[i] = new DataItem<>(new EntityDataAccessor<>(i, EntityDataSerializers.BYTE), (byte) 0);
		}
	}
}
//?}
