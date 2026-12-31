package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.11 {
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleMap;
import net.minecraft.world.level.gamerules.GameRules;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A world only has the rules that were there when it opened. One of a new mod starts with its usual value. */
@Mixin(GameRules.class)
abstract class GameRulesMixin {
	@Shadow
	@Final
	private GameRuleMap rules;

	@Inject(method = "get", at = @At("HEAD"))
	private void livemods$beforeGet(GameRule<?> rule, CallbackInfoReturnable<Object> info) {
		livemods$learn(rule);
	}

	@Inject(method = "set(Lnet/minecraft/world/level/gamerules/GameRule;Ljava/lang/Object;Lnet/minecraft/server/MinecraftServer;)V", at = @At("HEAD"))
	private void livemods$beforeSet(GameRule<?> rule, Object value, MinecraftServer server, CallbackInfo info) {
		livemods$learn(rule);
	}

	@Unique
	private <T> void livemods$learn(GameRule<T> rule) {
		if (rules.has(rule)) return;
		// one of the game is missing on purpose, if it belongs to an experiment that is off
		Identifier name = BuiltInRegistries.GAME_RULE.getKey(rule);
		if (name != null && !name.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) rules.set(rule, rule.defaultValue());
	}
}
//?}
