package dev.qdhshamiro.livemods.engine.boost;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.util.Annotations;

/**
 * What mods do at the end of the start of a class, although the class has started long ago. That is only right where the
 * game looks things up when it needs them. Most lists of the game are closed or copied by then, so these are the exceptions.
 */
final class LateStart {
	/** Internal names, with the names of old and new versions of the game. */
	static final Set<String> TABLES = new HashSet<>(List.of(
			// lines of the debug screen: read each time it is shown
			"net/minecraft/class_11631", "net/minecraft/client/gui/components/debug/DebugScreenEntries",
			// what is not prepared when resources load, the graphics card prepares at the first use
			"net/minecraft/class_10799", "net/minecraft/client/renderer/RenderPipelines"));
	/** Mixins that only matter while a class starts. Without them everything is like in the game itself. */
	static final Set<String> OVER = new HashSet<>(List.of(
			// calculates the same sines with a smaller table, but throws away the one that the game has read already
			"net.caffeinemc.mods.lithium.mixin.math.sine_lut.MthMixin",
			// tells the game that no developer runs it, which it knows
			"fi.dy.masa.malilib.mixin.test.MixinSharedConstants",
			// lets a setting from the command line win over the one of the game
			"me.steinborn.krypton.mixin.shared.debugaid.ResourceLeakDetectorDisableConditionalMixin"));

	private LateStart() {
	}

	/** @param mixin class name */
	static boolean isOver(String mixin) {
		return OVER.contains(mixin);
	}

	/** Whether the handler may run now instead of at the end of the start of this class. */
	static boolean canRun(String type, MethodNode handler) {
		AnnotationNode inject = Annotations.getVisible(handler, Inject.class);
		if (inject == null || !TABLES.contains(type) || (handler.access & Opcodes.ACC_STATIC) == 0) return false;
		if (!handler.desc.equals('(' + Type.getDescriptor(CallbackInfo.class) + ")V")) return false;
		List<String> methods = Annotations.getValue(inject, "method", true);
		if (methods.isEmpty() || !methods.stream().allMatch(method -> method.equals("<clinit>") || method.equals("<clinit>()V"))) return false;
		for (AnnotationNode at : Annotations.<AnnotationNode>getValue(inject, "at", true)) {
			String place = Annotations.getValue(at, "value");
			if (!"RETURN".equals(place) && !"TAIL".equals(place)) return false;
		}
		return true;
	}
}
