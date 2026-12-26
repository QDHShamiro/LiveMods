package dev.qdhshamiro.livemods.restart;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

import dev.qdhshamiro.livemods.engine.board.SafetyNet;

/** Where the errors of the game arrive before they end it. */
public final class KeepGoing {
	private KeepGoing() {
	}

	/** @return whether the game can go on. Main thread, after a frame that did not get to its end */
	public static boolean afterFrame(Throwable problem) {
		if (problem instanceof OutOfMemoryError || !SafetyNet.holds(problem)) return false;
		//? if >=1.20.5 {
		RenderSystem.getModelViewStack().clear();
		//?} else {
		/*while (!RenderSystem.getModelViewStack().clear()) RenderSystem.getModelViewStack().popPose();
		*///?}
		return true;
	}

	/** Runs a tick of the world of a single player, which has a thread of its own. */
	public static void tick(Runnable tick) {
		try {
			tick.run();
		} catch (RuntimeException | Error problem) {
			if (!after(problem)) throw problem;
		}
	}

	/** Like {@link #afterFrame} for every other thread. The main thread takes the change back a moment later. */
	public static boolean after(Throwable problem) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || problem instanceof OutOfMemoryError || !SafetyNet.canHold(problem)) return false;
		client.execute(() -> SafetyNet.holds(problem));
		return true;
	}
}
