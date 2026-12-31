package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.5 {
import java.util.List;

import net.minecraft.network.codec.IdDispatchCodec;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(IdDispatchCodec.class)
public interface PacketListAccess {
	@Accessor("byId")
	List<Object> livemods$all();

	@Mutable
	@Accessor("byId")
	void livemods$setAll(List<Object> all);

	@Accessor("toId")
	Object2IntMap<Object> livemods$numbers();

	@Mutable
	@Accessor("toId")
	void livemods$setNumbers(Object2IntMap<Object> numbers);
}
//?}
