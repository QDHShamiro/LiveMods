package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.5 {
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.ProtocolInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PacketDecoder.class)
public interface PacketDecoderAccess {
	@Accessor("protocolInfo")
	ProtocolInfo<?> livemods$protocol();
}
//?}
