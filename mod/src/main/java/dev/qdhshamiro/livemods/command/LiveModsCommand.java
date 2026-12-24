package dev.qdhshamiro.livemods.command;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.change.Changes.Outcome;
import dev.qdhshamiro.livemods.restart.GameRestart;

/** {@code /livemods on|off|remove <mod>}, {@code /livemods undo} and {@code /livemods restart} */
public final class LiveModsCommand {
	private interface Action {
		Optional<Outcome> run(String mod);
	}

	private LiveModsCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(literal("livemods")
				.then(forMod("on", mod -> !SwitchBoard.preview(mod, true).isEmpty(), mod -> LiveMods.changes().turn(mod, true)))
				.then(forMod("off", mod -> !SwitchBoard.preview(mod, false).isEmpty(), mod -> LiveMods.changes().turn(mod, false)))
				.then(forMod("remove", mod -> LiveMods.changes().jarOf(mod).isPresent(), mod -> LiveMods.changes().remove(mod)))
				.then(literal("undo").executes(command -> later(command, () -> LiveMods.changes().undo())))
				.then(literal("restart").executes(command -> {
					command.getSource().getClient().schedule(GameRestart::now);
					return 1;
				}))));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> forMod(String name, Predicate<String> fits, Action action) {
		return literal(name).then(argument("mod", StringArgumentType.word())
				.suggests((command, builder) -> SharedSuggestionProvider.suggest(
						FabricLoader.getInstance().getAllMods().stream().map(mod -> mod.getMetadata().getId()).filter(fits), builder))
				.executes(command -> {
					String mod = StringArgumentType.getString(command, "mod");
					return later(command, () -> action.run(mod));
				}));
	}

	/** Not right away, because the commands themselves may be about to change. */
	private static int later(CommandContext<FabricClientCommandSource> command, Supplier<Optional<Outcome>> action) {
		FabricClientCommandSource source = command.getSource();
		source.getClient().schedule(() -> action.get().ifPresentOrElse(outcome -> report(source, outcome),
				() -> source.sendError(Component.literal("Nothing to change"))));
		return 1;
	}

	private static void report(FabricClientCommandSource source, Outcome outcome) {
		say(source, "On", outcome.change().on());
		say(source, "Off", outcome.change().off());
		source.sendFeedback(Component.literal(String.format(Locale.ROOT, "%.1f ms", outcome.nanos() / 1e6)));
		if (!outcome.missing().isEmpty()) say(source, "Back after /livemods restart", outcome.missing());
		outcome.problems().forEach(problem -> source.sendError(Component.literal(problem)));
	}

	private static void say(FabricClientCommandSource source, String what, List<String> mods) {
		if (!mods.isEmpty()) source.sendFeedback(Component.literal(what + ": " + String.join(", ", mods)));
	}
}
