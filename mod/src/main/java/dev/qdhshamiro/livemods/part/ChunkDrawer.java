package dev.qdhshamiro.livemods.part;

import java.util.BitSet;

import net.minecraft.client.Minecraft;
//? if >=1.20.3 {
import net.minecraft.client.renderer.SectionBufferBuilderPool;
//?} else if >=1.20.2 {
/*import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
*///?} else {
/*import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
*///?}

import dev.qdhshamiro.livemods.engine.compat.SodiumChunks;
//? if >=1.20.3 {
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import dev.qdhshamiro.livemods.mixin.RenderBuffersAccess;
//?} else {
/*import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
*///?}

/**
 * Sodium draws the blocks on its own, so when the game starts it takes away the memory the game would build chunks in.
 * Without that memory the world stays empty after Sodium goes off.
 */
final class ChunkDrawer {
	//? if >=1.20.3 {
	private SectionBufferBuilderPool ofMod;
	private SectionBufferBuilderPool ofGame;
	//?}

	/** @return whether one of these mods draws the blocks instead of the game */
	boolean isAmong(BitSet gates) {
		//? if >=1.20.3 {
		Minecraft client = Minecraft.getInstance();
		return ModOwners.isFrom(client.renderBuffers().sectionBufferPool(), gates) || ofMod != null && ModOwners.isFrom(ofMod, gates);
		//?} else {
		/*return gates.stream().mapToObj(Gates::nameOf)
				.flatMap(mod -> HookRegistry.of(mod).stream())
				//? if >=1.20.2
				//.anyMatch(hook -> hook.target().equals(SectionRenderDispatcher.class.getName()));
				//? else
				//.anyMatch(hook -> hook.target().equals(ChunkRenderDispatcher.class.getName()));
		*///?}
	}

	/** As if the player left the world. Whoever draws it gives back what it keeps for it. */
	void leave() {
		Minecraft client = Minecraft.getInstance();
		client.levelRenderer.setLevel(null);
		//? if >=26.2
		//client.levelRenderer.resetLevelRenderData();
	}

	/** Someone else draws from now on. */
	void change(boolean on) throws ReflectiveOperationException {
		Minecraft client = Minecraft.getInstance();
		if (on) leave();
		//? if >=1.20.3
		usePool(client, on);
		if (client.level == null) return;
		if (on) SodiumChunks.recount(client.level, NearChunks.of(client).mapToLong(chunk -> chunk.getPos().toLong()).toArray());
		client.levelRenderer.setLevel(client.level);
	}

	//? if >=1.20.3 {
	private void usePool(Minecraft client, boolean on) {
		if (!on) {
			ofMod = client.renderBuffers().sectionBufferPool();
			// stays for the next time, the game never gives this memory back either
			if (ofGame == null) ofGame = SectionBufferBuilderPool.allocate(Runtime.getRuntime().availableProcessors());
		}
		((RenderBuffersAccess) client.renderBuffers()).livemods$use(on ? ofMod : ofGame);
	}
	//?}
}
