package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.6 {
import java.util.Map;
import java.util.function.Function;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.StatusBarHeightProvider;
import net.fabricmc.fabric.impl.client.rendering.hud.HudStatusBarHeightRegistryImpl;

import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.part.HudBars;

@Mixin(value = HudStatusBarHeightRegistryImpl.class, remap = false)
abstract class HudBarsMixin {
	@Shadow
	@Final
	private static Map<Identifier, StatusBarHeightProvider> LEFT_HEIGHT_PROVIDERS;
	@Shadow
	@Final
	private static Map<Identifier, StatusBarHeightProvider> RIGHT_HEIGHT_PROVIDERS;
	/** Null until everything is added up. From then on nothing can be added. */
	//? if <26.3 {
	@Shadow
	private static Map<Identifier, ?> resolvedHeightProviders;
	//?} else {
	/*@Shadow
	private static Map<Identifier, ?> yPosProviders;
	*///?}

	@Shadow
	private static void init() {
	}

	//? if <26.3
	@Inject(method = {"addLeft", "addRight"}, at = @At("HEAD"))
	//? else
	//@Inject(method = {"addLeft", "addRight", "replaceLeft", "replaceRight"}, at = @At("HEAD"))
	private static void livemods$open(CallbackInfo info) {
		Map<Identifier, ?> done = livemods$done(null);
		if (done == null) return;
		if (!HudBars.isLate()) livemods$done(done);
		else LiveLoader.afterStart(() -> livemods$close(done));
	}

	@Unique
	private static Map<Identifier, ?> livemods$done(Map<Identifier, ?> next) {
		//? if <26.3 {
		Map<Identifier, ?> now = resolvedHeightProviders;
		resolvedHeightProviders = next;
		//?} else {
		/*Map<Identifier, ?> now = yPosProviders;
		yPosProviders = next;
		*///?}
		return now;
	}

	@Unique
	private static void livemods$close(Map<Identifier, ?> before) {
		livemods$done(before); // the HUD needs one, also if a mod has made a mistake
		init();
	}

	@ModifyVariable(method = "addLeft", at = @At("HEAD"), argsOnly = true)
	private static StatusBarHeightProvider livemods$left(StatusBarHeightProvider height, Identifier id) {
		return HudBars.added(height, LEFT_HEIGHT_PROVIDERS.get(id));
	}

	@ModifyVariable(method = "addRight", at = @At("HEAD"), argsOnly = true)
	private static StatusBarHeightProvider livemods$right(StatusBarHeightProvider height, Identifier id) {
		return HudBars.added(height, RIGHT_HEIGHT_PROVIDERS.get(id));
	}

	@Inject(method = "init", at = @At("HEAD"))
	private static void livemods$start(CallbackInfo info) {
		HudBars.start(LEFT_HEIGHT_PROVIDERS);
		HudBars.start(RIGHT_HEIGHT_PROVIDERS);
	}

	@WrapOperation(method = "replaceVanillaElement", at = @At(value = "INVOKE", target = "Lnet/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry;replaceElement"))
	private static void livemods$move(Identifier id, Function<HudElement, HudElement> move, Operation<Void> original) {
		if (HudBars.moves(id, move)) original.call(id, HudBars.moving(id));
	}
	//? if >=26.3 {

	/*// what a mod wants to change is changed only once
	@Inject(method = "applyHeightProviderReplacers", at = @At("TAIL"))
	private static void livemods$replaced(Map<Identifier, StatusBarHeightProvider> heights, Map<Identifier, Function<StatusBarHeightProvider, StatusBarHeightProvider>> replacers, CallbackInfo info) {
		replacers.clear();
	}
	*///?}
}
//?}
