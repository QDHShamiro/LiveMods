package dev.qdhshamiro.livemods.command;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import java.io.IOException;
import java.nio.file.Path;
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
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.change.Changes.Outcome;
import dev.qdhshamiro.livemods.engine.library.Installer;
import dev.qdhshamiro.livemods.engine.library.Library.Place;
import dev.qdhshamiro.livemods.menu.Entrances;
import dev.qdhshamiro.livemods.restart.GameRestart;

/** {@code /livemods} for the menu, {@code on|off|remove <mod>}, {@code add <file>}, {@code undo}, {@code restart} and {@code boost on|off} */
public final class LiveModsCommand {
	private interface Action {
		Optional<Outcome> run(String mod);
	}

	private LiveModsCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(literal("livemods")
				.executes(command -> {
					// the chat closes first
					command.getSource().getClient().schedule(Entrances::open);
					return 1;
				})
				.then(forMod("on", mod -> LiveMods.changes().canTurn(mod, true), mod -> LiveMods.changes().turn(mod, true)))
				.then(forMod("off", mod -> LiveMods.changes().canTurn(mod, false), mod -> LiveMods.changes().turn(mod, false)))
				.then(forMod("remove", mod -> LiveMods.changes().jarOf(mod).isPresent(), mod -> LiveMods.changes().remove(mod)))
				.then(literal("add").then(argument("file", StringArgumentType.greedyString())
						.suggests((command, builder) -> SharedSuggestionProvider.suggest(waiting(), builder))
						.executes(command -> add(command.getSource(), StringArgumentType.getString(command, "file")))))
				.then(literal("boost")
						.then(literal("on").executes(command -> boost(command.getSource(), true)))
						.then(literal("off").executes(command -> boost(command.getSource(), false))))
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

	private static List<String> waiting() {
		try {
			return LiveMods.library().scan().stream().filter(item -> item.place() == Place.WAITING).map(item -> item.jar().getFileName().toString()).toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static int add(FabricClientCommandSource source, String file) {
		Path jar = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().resolve("mods").resolve(Path.of(file).getFileName());
		LiveMods.installer().join(jar).whenComplete((report, problem) -> {
			if (report == null) {
				source.sendError(Component.literal(Installer.reason(problem)));
				return;
			}
			report(source, report.outcome());
			if (report.later() != null) source.sendFeedback(Component.literal(report.later()));
		});
		return 1;
	}

	private static int boost(FabricClientCommandSource source, boolean on) {
		try {
			LiveMods.settings().setBoost(on);
			source.sendFeedback(Component.literal(on ? "Boost is on, more mods can join without a restart" : "Boost is off after the next start"));
			return 1;
		} catch (IOException e) {
			source.sendError(Component.literal("Not saved: " + e));
			return 0;
		}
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
		say(source, "Only after /livemods restart", outcome.missing());
		say(source, "Not completely before /livemods restart", outcome.change().on().stream().filter(mod -> !LateMods.skipped(mod).isEmpty()).toList());
		outcome.problems().forEach(problem -> source.sendError(Component.literal(problem)));
	}

	private static void say(FabricClientCommandSource source, String what, List<String> mods) {
		if (!mods.isEmpty()) source.sendFeedback(Component.literal(what + ": " + String.join(", ", mods)));
	}
}
