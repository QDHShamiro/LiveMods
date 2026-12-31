package dev.qdhshamiro.livemods;

import java.util.List;
import java.util.stream.Stream;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;

import dev.qdhshamiro.livemods.command.LiveModsCommand;
import dev.qdhshamiro.livemods.engine.board.SafetyNet;
import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.LateMods;
import dev.qdhshamiro.livemods.engine.change.Changes;
import dev.qdhshamiro.livemods.engine.compat.IrisShaders;
import dev.qdhshamiro.livemods.engine.compat.LateAnimations;
import dev.qdhshamiro.livemods.engine.compat.Libraries;
import dev.qdhshamiro.livemods.engine.library.Installer;
import dev.qdhshamiro.livemods.engine.library.Library;
import dev.qdhshamiro.livemods.engine.menu.Desk;
import dev.qdhshamiro.livemods.engine.menu.Menu;
import dev.qdhshamiro.livemods.engine.profile.Profiles;
import dev.qdhshamiro.livemods.engine.settings.Settings;
import dev.qdhshamiro.livemods.engine.source.Downloads;
import dev.qdhshamiro.livemods.menu.Entrances;
import dev.qdhshamiro.livemods.menu.GameBridge;
import dev.qdhshamiro.livemods.menu.ServerWatch;
import dev.qdhshamiro.livemods.part.ChunkPart;
import dev.qdhshamiro.livemods.part.ChunkTickets;
import dev.qdhshamiro.livemods.part.CommandPart;
//? if >=1.20.5
import dev.qdhshamiro.livemods.part.EntityData;
import dev.qdhshamiro.livemods.part.FirstReading;
import dev.qdhshamiro.livemods.part.HeldWorld;
import dev.qdhshamiro.livemods.part.HudPart;
//? if >=26.4
//import dev.qdhshamiro.livemods.part.LateParticles;
import dev.qdhshamiro.livemods.part.KeyPart;
import dev.qdhshamiro.livemods.part.LateBoats;
import dev.qdhshamiro.livemods.part.LateConfigs;
import dev.qdhshamiro.livemods.part.LateRegistries;
import dev.qdhshamiro.livemods.part.MissedAttributes;
import dev.qdhshamiro.livemods.part.MissedCreation;
import dev.qdhshamiro.livemods.part.MissedData;
import dev.qdhshamiro.livemods.part.MissedStart;
import dev.qdhshamiro.livemods.part.MissedWorld;
import dev.qdhshamiro.livemods.part.MovingPictures;
//? if >=1.21.5
import dev.qdhshamiro.livemods.part.PacketNumbers;
import dev.qdhshamiro.livemods.part.PacketPart;
import dev.qdhshamiro.livemods.part.RegistryPart;
import dev.qdhshamiro.livemods.part.ResourcePart;
import dev.qdhshamiro.livemods.part.SectionCounts;
import dev.qdhshamiro.livemods.part.SessionPart;
import dev.qdhshamiro.livemods.part.TextKinds;
import dev.qdhshamiro.livemods.part.WorldWeaver;
import dev.qdhshamiro.livemods.restart.FirstTick;
import dev.qdhshamiro.livemods.restart.GameRestart;

/** Puts everything together. All of it belongs to the main thread of the game, unless it says something else. */
public final class LiveMods implements ClientModInitializer {
	private static Settings settings;
	private static Library library;
	private static Changes changes;
	private static Installer installer;
	private static Desk desk;
	private static Menu menu;

	public static Settings settings() {
		return settings;
	}

	public static Library library() {
		return library;
	}

	/** What the player changed. */
	public static Changes changes() {
		return changes;
	}

	public static Installer installer() {
		return installer;
	}

	/** What is behind the menu, also while it is closed. */
	public static Desk desk() {
		return desk;
	}

	public static Menu menu() {
		return menu;
	}

	@Override
	public void onInitializeClient() {
		GameBridge game = new GameBridge();
		settings = new Settings(FabricLoader.getInstance().getConfigDir());
		library = new Library(game.folder());
		changes = new Changes(game.folder());
		installer = new Installer(game.folder(), game.version(), library, changes, new Downloads()::get, game.background(), game.main(), settings::boost);
		installer.rescueWith(GameRestart.rescue());
		desk = new Desk(game, settings, library, changes, installer, new Profiles(game.folder()));
		menu = new Menu(desk);
		FirstReading reading = new FirstReading();
		// what is first here holds the world while others open lists for new mods, and hooks ask for attributes right away.
		// New mods read their files when the parts of the game are ready and before they hear about a world.
		// Commands come after the missed start, some mods cannot register theirs before they have heard that the game loaded.
		// The session comes late, a mod that joins again wants its keys, packets and commands back
		List.of(new HeldWorld(), new MissedAttributes(), new Libraries(Minecraft::getInstance), new TextKinds(), new ResourcePart(reading), new MovingPictures(), new KeyPart(), new PacketPart(),
				//? if >=1.21.5
				new PacketNumbers(),
				//? if >=26.4
				//new LateParticles(),
				new HudPart(),
				new RegistryPart(), new MissedCreation(), new IrisShaders(), reading,
				//? if >=1.20.5
				new EntityData(),
				new LateConfigs(), new WorldWeaver(), new LateBoats(), new MissedStart(), new LateAnimations(LiveMods::players), new CommandPart(), new ChunkPart(), new SectionCounts(), new ChunkTickets(), new SessionPart(), new MissedWorld(), new MissedData()).forEach(SwitchBoard::add);
		SafetyNet.tell(text -> desk().tell(text));
		MissedCreation.prepare();
		LateMods.whenReplaced(LateRegistries::replace);
		LiveModsCommand.register();
		Entrances.register();
		ServerWatch.register();
		ClientTickEvents.END_CLIENT_TICK.register(new FirstTick());
		ClientTickEvents.END_CLIENT_TICK.register(client -> desk.tick());
		ClientTickEvents.END_CLIENT_TICK.register(GameRestart::tick);
	}

	private static Stream<?> players() {
		Minecraft client = Minecraft.getInstance();
		return client.level == null ? Stream.of() : client.level.players().stream();
	}
}
