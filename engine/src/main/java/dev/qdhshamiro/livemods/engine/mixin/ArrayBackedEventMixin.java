package dev.qdhshamiro.livemods.engine.mixin;

import java.util.BitSet;
import java.util.function.Function;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.engine.event.EventSwitch;
import dev.qdhshamiro.livemods.engine.event.SwitchableEvent;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/** The events of Fabric API. These parts are the same from Minecraft 1.20.1 to 26.4. */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.base.event.ArrayBackedEvent", remap = false)
abstract class ArrayBackedEventMixin implements SwitchableEvent {
	@Shadow
	private Object[] handlers;
	@Shadow
	@Final
	private Object lock;
	@Shadow
	@Final
	private Function<Object[], Object> invokerFactory;

	/** A new mod has made it at its start. */
	@Unique
	private boolean livemods$isNew;

	@Shadow
	abstract void update();

	@Inject(method = "<init>*", at = @At("TAIL"))
	private void livemods$made(CallbackInfo info) {
		livemods$isNew = Gates.isStarting();
	}

	@Override
	public void livemods$refresh(BitSet gates) {
		synchronized (lock) {
			if (EventSwitch.concerns(handlers, gates)) update();
		}
	}

	@Override
	public boolean livemods$concerns(BitSet gates) {
		return EventSwitch.concerns(handlers, gates);
	}

	@Override
	public Object livemods$only(BitSet gates) {
		return invokerFactory.apply(EventSwitch.only(handlers, gates));
	}

	@ModifyArg(method = "register*", index = 0, at = @At(value = "INVOKE", ordinal = 1,
			target = "Ljava/util/Objects;requireNonNull(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;"))
	private Object livemods$registering(Object listener) {
		return ModOwners.remember(listener);
	}

	@ModifyExpressionValue(method = "update", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Lnet/fabricmc/fabric/impl/base/event/ArrayBackedEvent;handlers:[Ljava/lang/Object;"))
	private Object[] livemods$onlyActive(Object[] all) {
		return livemods$isNew ? EventSwitch.activeOrStarting(all) : EventSwitch.active(all);
	}
}
