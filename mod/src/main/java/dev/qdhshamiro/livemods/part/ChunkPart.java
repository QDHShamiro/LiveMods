package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
//? if >=1.21 {
import net.minecraft.client.renderer.chunk.SectionCompiler;
//?} else if >=1.20.2 {
/*import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
*///?} else {
/*import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
*///?}
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/** Blocks are drawn once and kept. If a mod changes how, the world has to be built again to show it. */
public final class ChunkPart implements SwitchBoard.Part {
	private static final Set<String> BLOCK_LOOKS = Set.of(
			LevelRenderer.class.getName(),
			//? if >=1.21
			SectionCompiler.class.getName(),
			//? else if >=1.20.2
			//SectionRenderDispatcher.class.getName(),
			//? else
			//ChunkRenderDispatcher.class.getName(),
			BlockRenderDispatcher.class.getName(),
			ModelBlockRenderer.class.getName(),
			//? if >=26.1
			//net.minecraft.client.renderer.block.BlockModelLighter.class.getName(),
			LiquidBlockRenderer.class.getName(),
			Block.class.getName(),
			BlockBehaviour.class.getName(),
			BlockBehaviour.BlockStateBase.class.getName());

	private final ChunkDrawer drawer = new ChunkDrawer();

	@Override
	public String name() {
		return "chunks";
	}

	@Override
	public void beforeOff(BitSet gates) {
		if (drawer.isAmong(gates)) drawer.leave();
	}

	@Override
	public void after(BitSet gates, boolean on) throws ReflectiveOperationException {
		if (drawer.isAmong(gates)) {
			drawer.change(gates, on);
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) return;
		boolean changed = gates.stream().mapToObj(Gates::nameOf)
				.flatMap(mod -> HookRegistry.of(mod).stream())
				.anyMatch(hook -> BLOCK_LOOKS.stream().anyMatch(name -> hook.target().equals(name) || hook.target().startsWith(name + "$")));
		if (changed) client.levelRenderer.allChanged();
	}
}
