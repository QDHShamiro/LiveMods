package dev.qdhshamiro.livemods.mixin;

//? if >=1.20 {
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The creative menu fills its tabs again once it has forgotten for whom it did that. */
@Mixin(CreativeModeTabs.class)
public interface CreativeTabsAccess {
	@Accessor("CACHED_PARAMETERS")
	static void livemods$forget(CreativeModeTab.ItemDisplayParameters parameters) {
		throw new AssertionError();
	}
}
//?}
