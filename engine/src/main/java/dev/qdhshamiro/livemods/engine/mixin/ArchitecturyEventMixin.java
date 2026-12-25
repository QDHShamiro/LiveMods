package dev.qdhshamiro.livemods.engine.mixin;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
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

/** The events of Architectury API, version 9 to 23. */
@Pseudo
@Mixin(targets = "dev.architectury.event.EventFactory$EventImpl", remap = false)
abstract class ArchitecturyEventMixin implements SwitchableEvent {
	@Shadow
	private Object invoker;
	@Shadow
	@Final
	private Function<List<?>, Object> function;
	@Shadow
	private ArrayList<?> listeners;

	@Shadow
	public abstract void update();

	@Inject(method = "<init>", at = @At("TAIL"))
	private void livemods$made(CallbackInfo info) {
		EventSwitch.track(this);
	}

	/** The invoker must not be null for a moment, the server may be asking for it. */
	@Override
	public void livemods$refresh(BitSet gates) {
		if (invoker != null && livemods$concerns(gates)) update();
	}

	@Override
	public boolean livemods$concerns(BitSet gates) {
		return EventSwitch.concerns(EventSwitch.unwrap(listeners), gates);
	}

	@Override
	public Object livemods$only(BitSet gates) {
		return function.apply(List.of(EventSwitch.only(EventSwitch.unwrap(listeners), gates)));
	}

	@ModifyExpressionValue(method = "name=/^(update|sortedListeners)$/", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Ldev/architectury/event/EventFactory$EventImpl;listeners:Ljava/util/ArrayList;"))
	private ArrayList<?> livemods$onlyActive(ArrayList<?> all) {
		return EventSwitch.active(all);
	}
}
