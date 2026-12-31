package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.5 {
import net.minecraft.network.Connection;

import io.netty.channel.Channel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Connection.class)
public interface ConnectionAccess {
	@Accessor("channel")
	Channel livemods$channel();
}
//?}
