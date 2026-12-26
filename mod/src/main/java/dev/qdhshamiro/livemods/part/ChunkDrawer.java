package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.Set;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
//? if >=26.2
//import net.minecraft.core.SectionPos;
//? if >=1.20.3 {
import net.minecraft.client.renderer.SectionBufferBuilderPool;
//?} else if >=1.20.2 {
/*import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
*///?} else {
/*import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
*///?}

import dev.qdhshamiro.livemods.engine.compat.SodiumChunks;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
//? if >=1.20.3 {
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import dev.qdhshamiro.livemods.mixin.RenderBuffersAccess;
//?}

/**
 * Sodium draws the blocks on its own, so when the game starts it takes away the memory the game would build chunks in.
 * Without that memory the world stays empty after Sodium goes off. It also has to hear which world it draws, like every
 * mod that waits for that moment. So the world is given to all of them again.
 */
final class ChunkDrawer {
	/** What the game gives the world to that it draws. */
	private static final Set<String> DRAWERS = Set.of(
			//? if >=26.2
			//net.minecraft.client.renderer.extract.LevelExtractor.class.getName(),
			LevelRenderer.class.getName());
	private static final String GETS_WORLD = "(" + ClientLevel.class.descriptorString();

	//? if >=1.20.3 {
	private SectionBufferBuilderPool ofMod;
	private SectionBufferBuilderPool ofGame;
	//?}

	/** @return whether one of these mods draws the blocks instead of the game, or wants to know which world is drawn */
	boolean isAmong(BitSet gates) {
		//? if >=1.20.3 {
		if (isPoolOf(Minecraft.getInstance(), gates) || isOldPoolOf(gates)) return true;
		//?} else if >=1.20.2 {
		/*if (hooks(gates).anyMatch(hook -> hook.target().equals(SectionRenderDispatcher.class.getName()))) return true;
		*///?} else {
		/*if (hooks(gates).anyMatch(hook -> hook.target().equals(ChunkRenderDispatcher.class.getName()))) return true;
		*///?}
		return hooks(gates).anyMatch(hook -> DRAWERS.contains(hook.target()) && hook.into().stream().anyMatch(method -> method.contains(GETS_WORLD)));
	}

	private static Stream<Hook> hooks(BitSet gates) {
		return gates.stream().mapToObj(Gates::nameOf).flatMap(mod -> HookRegistry.of(mod).stream());
	}

	/** As if the player left the world. Whoever draws it gives back what it keeps for it. */
	void leave() {
		Minecraft client = Minecraft.getInstance();
		client.levelRenderer.setLevel(null);
		//? if >=26.2
		//client.levelRenderer.resetLevelRenderData();
	}

	/** Someone else draws from now on. */
	void change(BitSet gates, boolean on) throws ReflectiveOperationException {
		Minecraft client = Minecraft.getInstance();
		if (on) leave();
		//? if >=1.20.3
		usePool(client, gates, on);
		if (client.level == null) return;
		if (on) SodiumChunks.recount(client.level, NearChunks.of(client).mapToLong(chunk -> chunk.getPos().toLong()).toArray());
		client.levelRenderer.setLevel(client.level);
		//? if >=26.2
		//countAgain(client);
	}

	//? if >=26.2 {
	/*// The game only hears which chunks come and go, and with the old picture of the world it has forgotten all that are there.
	private static void countAgain(Minecraft client) {
		var chunks = client.level.getChunkSource();
		NearChunks.of(client).forEach(chunk -> {
			var place = chunk.getPos();
			chunks.addedLoadedChunks().add(place.pack());
			for (int i = 0; i < chunk.getSectionsCount(); i++) {
				if (chunk.getSection(i).hasOnlyAir()) chunks.addedEmptySections().add(SectionPos.asLong(place.x(), chunk.getSectionYFromSectionIndex(i), place.z()));
			}
		});
	}
	*///?}

	//? if >=1.20.3 {
	private static boolean isPoolOf(Minecraft client, BitSet gates) {
		return ModOwners.isFrom(client.renderBuffers().sectionBufferPool(), gates);
	}

	private boolean isOldPoolOf(BitSet gates) {
		return ofMod != null && ModOwners.isFrom(ofMod, gates);
	}

	/** A mod that joined later has never taken the memory away. */
	private void usePool(Minecraft client, BitSet gates, boolean on) {
		RenderBuffersAccess buffers = (RenderBuffersAccess) client.renderBuffers();
		if (on) {
			if (isOldPoolOf(gates)) buffers.livemods$use(ofMod);
		} else if (isPoolOf(client, gates)) {
			ofMod = client.renderBuffers().sectionBufferPool();
			// stays for the next time, the game never gives this memory back either
			if (ofGame == null) ofGame = SectionBufferBuilderPool.allocate(Runtime.getRuntime().availableProcessors());
			buffers.livemods$use(ofGame);
		}
	}
	//?}
}
