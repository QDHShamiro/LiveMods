package dev.qdhshamiro.livemods.command;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

import java.util.Locale;
import java.util.stream.Stream;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;

/** {@code /livemods on|off <mod>} */
public final class LiveModsCommand {
	private LiveModsCommand() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
				dispatcher.register(literal("livemods").then(change("on", true)).then(change("off", false))));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> change(String name, boolean on) {
		return literal(name).then(argument("mod", StringArgumentType.word())
				.suggests((context, builder) -> SharedSuggestionProvider.suggest(switchable(on), builder))
				.executes(context -> run(context, on)));
	}

	private static Stream<String> switchable(boolean on) {
		return FabricLoader.getInstance().getAllMods().stream().map(mod -> mod.getMetadata().getId())
				.filter(id -> !SwitchBoard.preview(id, on).isEmpty());
	}

	/** Not right away, because the commands themselves may be about to change. */
	private static int run(CommandContext<FabricClientCommandSource> context, boolean on) {
		String mod = StringArgumentType.getString(context, "mod");
		FabricClientCommandSource source = context.getSource();
		source.getClient().schedule(() -> report(source, mod, SwitchBoard.set(mod, on)));
		return 1;
	}

	private static void report(FabricClientCommandSource source, String mod, SwitchResult result) {
		if (result.moved().isEmpty()) {
			source.sendError(Component.literal("Nothing to change for " + mod));
			return;
		}
		String time = String.format(Locale.ROOT, "%.1f ms", result.nanos() / 1e6);
		source.sendFeedback(Component.literal((result.on() ? "On: " : "Off: ") + String.join(", ", result.moved()) + " (" + time + ")"));
		result.problems().forEach(problem -> source.sendError(Component.literal(problem)));
	}
}
