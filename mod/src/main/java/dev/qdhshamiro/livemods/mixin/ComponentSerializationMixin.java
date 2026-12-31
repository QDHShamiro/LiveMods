package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.11 {
import com.mojang.serialization.MapCodec;

import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.util.ExtraCodecs;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.engine.boost.MissedBoot;
import dev.qdhshamiro.livemods.part.TextKinds;

/** The game collects the kinds of text once at its start. The collection stays open for more. */
@Mixin(ComponentSerialization.class)
abstract class ComponentSerializationMixin {
	@Inject(method = "bootstrap", at = @At("TAIL"))
	private static void livemods$keep(ExtraCodecs.LateBoundIdMapper<String, MapCodec<? extends ComponentContents>> kinds, CallbackInfo info) {
		TextKinds.keep(kinds);
		MissedBoot.knowList(ComponentSerialization.class, kinds);
	}
}
//?}
