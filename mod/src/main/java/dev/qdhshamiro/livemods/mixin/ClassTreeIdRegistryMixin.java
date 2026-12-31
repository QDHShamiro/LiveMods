package dev.qdhshamiro.livemods.mixin;

//? if >=1.20.5 {
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ClassTreeIdRegistry;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qdhshamiro.livemods.part.EntityData;

/**
 * Each value of an entity has a number, and a kind of entity goes on where the one it is based on has stopped. A mod that
 * joins late would get one for all animals that some of them have used already, so it gets one after all of theirs.
 */
@Mixin(ClassTreeIdRegistry.class)
abstract class ClassTreeIdRegistryMixin {
	@Shadow
	@Final
	private Object2IntMap<Class<?>> classToLastIdCache;

	@Shadow
	public abstract int getLastIdFor(Class<?> type);

	@Inject(method = "define", at = @At("HEAD"), cancellable = true)
	private void livemods$afterAll(Class<?> type, CallbackInfoReturnable<Integer> info) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || !client.isGameLoadFinished()) return;
		List<Class<?>> children = classToLastIdCache.keySet().stream().filter(each -> each != type && type.isAssignableFrom(each)).toList();
		if (children.isEmpty()) return;
		int last = getLastIdFor(type);
		for (Class<?> each : children) last = Math.max(last, classToLastIdCache.getInt(each));
		for (Class<?> each : children) classToLastIdCache.put(each, last + 1);
		classToLastIdCache.put(type, last + 1);
		EntityData.hasGaps();
		info.setReturnValue(last + 1);
	}
}
//?}
