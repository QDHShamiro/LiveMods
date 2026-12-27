package mod.t.mixin;

import mini.game.Named;
import mod.t.Painted;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(Named.class)
interface NamedMixin extends Painted {
}
