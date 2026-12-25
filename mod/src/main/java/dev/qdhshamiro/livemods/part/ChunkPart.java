package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/** Blocks are drawn once and kept. If a mod changes how, the world has to be built again to show it. */
public final class ChunkPart implements SwitchBoard.Part {
	private static final Set<String> BLOCK_LOOKS = Set.of(
			LevelRenderer.class.getName(),
			SectionCompiler.class.getName(),
			BlockRenderDispatcher.class.getName(),
			ModelBlockRenderer.class.getName(),
			LiquidBlockRenderer.class.getName(),
			Block.class.getName(),
			BlockBehaviour.class.getName(),
			BlockBehaviour.BlockStateBase.class.getName());

	@Override
	public String name() {
		return "chunks";
	}

	@Override
	public void after(BitSet gates, boolean on) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) return;
		boolean changed = gates.stream().mapToObj(Gates::nameOf)
				.flatMap(mod -> HookRegistry.of(mod).stream())
				.anyMatch(hook -> BLOCK_LOOKS.contains(hook.target()));
		if (changed) client.levelRenderer.allChanged();
	}
}
