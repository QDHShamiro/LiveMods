package dev.qdhshamiro.livemods.mixin;

//? if >=26.4 {
/*import com.mojang.brigadier.CommandDispatcher;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import dev.qdhshamiro.livemods.part.OpenWorld;

// The game turns the commands into two other trees and forgets the first one, which some mods want to have.
@Mixin(Commands.class)
abstract class CommandTreesMixin {
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/SuggestionBox;fromFullTree(Lcom/mojang/brigadier/CommandDispatcher;)Lnet/minecraft/commands/SuggestionBox;"))
	private CommandDispatcher<CommandSourceStack> livemods$keep(CommandDispatcher<CommandSourceStack> commands) {
		OpenWorld.COMMANDS.put(this, commands);
		return commands;
	}
}
*///?}
