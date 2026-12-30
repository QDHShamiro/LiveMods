package mod.busy;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Has a thread of its own that is in the middle of loading a class while Mixin is locked, like the workers of C2ME. */
public class Busy implements IMixinConfigPlugin {
	/** What the thread did in the end, or null. */
	public static volatile String result;
	/** Whether it had to wait for Mixin. */
	public static volatile boolean waited;
	public static Thread worker;

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		if (worker != null) return;
		worker = new Thread(() -> result = Helper.help(), "busy");
		worker.setDaemon(true);
		worker.start();
		long end = System.nanoTime() + 10_000_000_000L;
		while (worker.isAlive() && System.nanoTime() < end) {
			if (worker.getState() == Thread.State.BLOCKED && isLoading(worker)) {
				waited = true;
				return;
			}
			Thread.onSpinWait();
		}
	}

	private static boolean isLoading(Thread thread) {
		for (StackTraceElement each : thread.getStackTrace()) {
			if (each.getClassName().endsWith("LateMixins") || each.getClassName().contains("LateMixins$")) return true;
		}
		return false;
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
