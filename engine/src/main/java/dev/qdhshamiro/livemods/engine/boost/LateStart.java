package dev.qdhshamiro.livemods.engine.boost;

import java.util.HashSet;
import java.util.List;
import java.util.Set;


/** What mods change at the start of a class although it makes no difference once the game runs, or would do harm by then. */
final class LateStart {
	/** Without these mixins everything is like in the game itself. */
	static final Set<String> OVER = new HashSet<>(List.of(
			// calculates the same sines with a smaller table, but throws away the one that the game has read already
			"net.caffeinemc.mods.lithium.mixin.math.sine_lut.MthMixin",
			// tells the game that no developer runs it, which it knows
			"fi.dy.masa.malilib.mixin.test.MixinSharedConstants",
			// lets a setting from the command line win over the one of the game
			"me.steinborn.krypton.mixin.shared.debugaid.ResourceLeakDetectorDisableConditionalMixin",
			// keeps the names of all entries in a smaller table that starts empty, so the game would make each name again and not find what it has under the old one
			"org.embeddedt.modernfix.common.mixin.perf.mojang_registry_size.ResourceKeyMixin"));

	private LateStart() {
	}

	/** @param mixin class name */
	static boolean isOver(String mixin) {
		return OVER.contains(mixin);
	}
}
