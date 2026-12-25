package mod.c.mixin.no;

import org.spongepowered.asm.mixin.Mixin;

import mini.game.Named;
import mini.game.Room;

@Mixin(Room.class)
abstract class KnownInterfaceMixin implements Named {
}
