package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.9 {
import java.util.List;

import net.minecraft.client.KeyMapping;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.Category.class)
public interface KeyCategoryAccess {
	@Accessor("SORT_ORDER")
	static List<KeyMapping.Category> livemods$order() {
		throw new AssertionError();
	}
}
//?}
