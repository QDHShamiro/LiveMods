package dev.qdhshamiro.livemods.mixin;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.fabricmc.fabric.impl.networking.AbstractNetworkAddon;
import net.fabricmc.fabric.impl.networking.GlobalReceiverRegistry;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.part.PacketPart;
import dev.qdhshamiro.livemods.part.ReceiverStore;

@Mixin(value = GlobalReceiverRegistry.class, remap = false)
abstract class GlobalReceiverRegistryMixin implements ReceiverStore {
	@Shadow
	@Final
	private Set<AbstractNetworkAddon<Object>> trackedAddons;
	@Unique
	private final Map<Identifier, Object> livemods$parked = new ConcurrentHashMap<>();

	@Shadow
	public abstract Map<Identifier, Object> getHandlers();

	@Shadow
	public abstract boolean registerGlobalReceiver(Identifier channel, Object handler);

	@Shadow
	public abstract Object unregisterGlobalReceiver(Identifier channel);

	@Inject(method = "<init>", at = @At("TAIL"))
	private void livemods$track(CallbackInfo info) {
		PacketPart.track(this);
	}

	@WrapMethod(method = "registerGlobalReceiver")
	private boolean livemods$register(Identifier channel, Object handler, Operation<Boolean> original) {
		return PacketPart.parks(this, channel, handler) || original.call(channel, handler);
	}

	@Override
	public Map<Identifier, Object> livemods$active() {
		return getHandlers();
	}

	@Override
	public Map<Identifier, Object> livemods$parked() {
		return livemods$parked;
	}

	@Override
	public void livemods$add(Identifier channel, Object receiver) {
		registerGlobalReceiver(channel, receiver);
	}

	@Override
	public void livemods$remove(Identifier channel) {
		unregisterGlobalReceiver(channel);
	}

	@Override
	public Collection<ReceiverStore> livemods$connections() {
		return trackedAddons.stream().map(ReceiverStore.class::cast).toList();
	}
}
