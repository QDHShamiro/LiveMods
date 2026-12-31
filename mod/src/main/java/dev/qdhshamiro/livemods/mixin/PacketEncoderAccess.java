package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.5 {
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.ProtocolInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PacketEncoder.class)
public interface PacketEncoderAccess {
	@Accessor("protocolInfo")
	ProtocolInfo<?> livemods$protocol();
}
//?}
