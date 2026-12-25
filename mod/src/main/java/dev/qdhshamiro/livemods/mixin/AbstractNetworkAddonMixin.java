package dev.qdhshamiro.livemods.mixin;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.fabricmc.fabric.impl.networking.AbstractNetworkAddon;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import dev.qdhshamiro.livemods.part.PacketPart;
import dev.qdhshamiro.livemods.part.ReceiverStore;

@Mixin(value = AbstractNetworkAddon.class, remap = false)
abstract class AbstractNetworkAddonMixin implements ReceiverStore {
	@Shadow
	@Final
	private Map<Identifier, Object> handlers;
	@Unique
	private final Map<Identifier, Object> livemods$parked = new ConcurrentHashMap<>();

	@Shadow
	public abstract boolean registerChannel(Identifier channel, Object handler);

	@Shadow
	public abstract Object unregisterChannel(Identifier channel);

	@WrapMethod(method = "registerChannel")
	private boolean livemods$register(Identifier channel, Object handler, Operation<Boolean> original) {
		return PacketPart.parks(this, channel, handler) || original.call(channel, handler);
	}

	@Override
	public Map<Identifier, Object> livemods$active() {
		return handlers;
	}

	@Override
	public Map<Identifier, Object> livemods$parked() {
		return livemods$parked;
	}

	@Override
	public void livemods$add(Identifier channel, Object receiver) {
		registerChannel(channel, receiver);
	}

	@Override
	public void livemods$remove(Identifier channel) {
		unregisterChannel(channel);
	}

	@Override
	public Collection<ReceiverStore> livemods$connections() {
		return List.of();
	}
}
