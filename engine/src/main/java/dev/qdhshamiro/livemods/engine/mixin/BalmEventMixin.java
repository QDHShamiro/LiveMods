package dev.qdhshamiro.livemods.engine.mixin;

import java.util.BitSet;
import java.util.function.Function;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.engine.event.EventSwitch;
import dev.qdhshamiro.livemods.engine.event.SwitchableEvent;

/** The events Balm made for itself since version 21.11, built like those of Fabric API. */
@Pseudo
@Mixin(targets = "net.blay09.mods.balm.platform.event.internal.ArrayBackedEvent", remap = false)
abstract class BalmEventMixin implements SwitchableEvent {
	@Shadow
	private Object[] handlers;
	@Shadow
	@Final
	private Object lock;
	@Shadow
	@Final
	private Function<Object[], Object> invokerFactory;

	@Shadow
	abstract void update();

	@Inject(method = "<init>", at = @At("TAIL"), require = 0)
	private void livemods$made(CallbackInfo info) {
		EventSwitch.track(this);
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

	@ModifyExpressionValue(method = "update", require = 0, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Lnet/blay09/mods/balm/platform/event/internal/ArrayBackedEvent;handlers:[Ljava/lang/Object;"))
	private Object[] livemods$onlyActive(Object[] all) {
		return EventSwitch.active(all);
	}
}
