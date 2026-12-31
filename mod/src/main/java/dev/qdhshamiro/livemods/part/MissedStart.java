package dev.qdhshamiro.livemods.part;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=1.21
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//? if >=1.21.4 <1.21.6 {
/*import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.fabricmc.fabric.impl.client.rendering.LayeredDrawerWrapperImpl;
*///?}

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import dev.qdhshamiro.livemods.engine.boost.LateObjects;
import dev.qdhshamiro.livemods.engine.boost.MissedOpening;
import dev.qdhshamiro.livemods.engine.gate.Gates;
//? if >=1.21.4 <1.21.6
//import dev.qdhshamiro.livemods.mixin.HudAccess;

/** The game and the world have started without the new mods. {@link SessionPart} goes on from here. */
public final class MissedStart extends LatePart {
	private static final Logger LOG = LogUtils.getLogger();
	private static final long LONGEST_WAIT = TimeUnit.SECONDS.toNanos(15);
	private static final int LONGEST_TICK = 1;
	/** Mods join in the middle of a turn, and the rest of it does not know them yet. */
	private static final int WHOLE_TURN = 2;
	private static final Queue<News> NEWS = new ConcurrentLinkedQueue<>();
	/** How often the game has gone through a tick and has drawn after it. */
	private static volatile int turns;
	private static boolean hasTicked;
	/** What a mod could not do yet, in the thread of the game. */
	private static final Queue<Retry> RETRIES = new ArrayDeque<>();

	private record Retry(Runnable action, int turn) {
	}

	/** What new mods still have to hear about a world, in its own thread. */
	private record News(MinecraftServer server, Runnable telling, int turn, long since) {
		/** Mods finish their own start in the first tick of the game or when it draws after it, and no world opens before that. */
		boolean isDue() {
			return turns - turn >= WHOLE_TURN || System.nanoTime() - since > LONGEST_WAIT;
		}

		/** A mod that fails here must not end the world. */
		void tell() {
			try {
				telling.run();
			} catch (RuntimeException | LinkageError e) {
				LOG.error("A new mod failed in the open world", e);
			}
		}
	}

	public MissedStart() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> hasTicked = true);
	}

	/** The game calls this whenever it has drawn. */
	public static void drawn() {
		HeldWorld.letGo();
		if (hasTicked) turns = turns + 1; // only this thread writes
		hasTicked = false;
		while (!RETRIES.isEmpty() && turns - RETRIES.peek().turn >= WHOLE_TURN) {
			try {
				RETRIES.remove().action.run();
			} catch (RuntimeException | LinkageError e) {
				LOG.error("A new mod failed in the open world", e);
			}
		}
	}

	/** Runs something again when the hooks of the mods have seen a whole tick of the game. */
	static void tryLater(Runnable action) {
		RETRIES.add(new Retry(action, turns));
	}

	/** @param telling runs in the thread of the world, in the order of these calls */
	static void tellLater(MinecraftServer server, Runnable telling) {
		NEWS.removeIf(each -> each.server != server); // it has closed in the meantime
		NEWS.add(new News(server, telling, turns, System.nanoTime()));
	}

	/** @return false if new mods know the world already. Then nothing has to wait */
	public static boolean tellAfterNews(MinecraftServer server, Runnable telling) {
		if (NEWS.stream().noneMatch(each -> each.server == server)) return false;
		tellLater(server, telling);
		return true;
	}

	/**
	 * A world asks this before it takes packets and before it moves on. A new mod has to know the world by then.
	 *
	 * @return false if it has to stand still, because a mod is not ready for it
	 */
	public static boolean tellNews() {
		for (News each : NEWS) {
			if (!each.server.isSameThread()) continue;
			if (!each.isDue()) return false;
			if (NEWS.remove(each)) each.tell();
		}
		return true;
	}

	@Override
	public String name() {
		return "start";
	}

	/** In the middle of a tick the hooks of a mod would run in a world that nobody has told it about. */
	@Override
	void expect(Minecraft client, BitSet mods) {
		HeldWorld.hold(client, LONGEST_TICK);
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		Consumer<Object> missed = LateObjects.missed(mods);
		MissedOpening opening = MissedOpening.of(mods);
		MinecraftServer server = client.getSingleplayerServer();
		if (server != null) tellLater(server, () -> tell(server, mods, missed, opening));

		//? if >=1.21.4 <1.21.6
		//Listeners.of(HudLayerRegistrationCallback.EVENT, mods).register(new LayeredDrawerWrapperImpl(((HudAccess) client.gui).livemods$layers()));
		clientStarted(client, mods);
		withoutWorld(client, () -> opening.ready(client));
		if (client.level != null && opening.isFor(TitleScreen.class)) menuOpened(client, opening);
		firstTick(client, mods);
		tellTags(client, mods);
		if (client.level == null) return;
		missed.accept(client.level);
		client.level.clearTintCaches(); // the game does this for every world it opens, and mods with their own colors prepare them then
		opened(client, opening);
		//? if >=1.21
		worldChanged(client, mods);
	}

	/** Mods look in their files for what belongs to a tag, so they hear this again when they have read those. */
	static void tellTags(Minecraft client, BitSet mods) {
		if (client.level != null) Listeners.of(CommonLifecycleEvents.TAGS_LOADED, mods).onTagsLoaded(client.level.registryAccess(), true);
	}

	/** The game gives the world to its parts one after the other, and some mods wait for one of those moments. */
	private static void opened(Minecraft client, MissedOpening opening) {
		ClientLevel level = client.level;
		LocalPlayer player = client.player;
		withoutWorld(client, () -> opening.run(client, level, () -> {
			client.level = level;
			client.player = player;
		}));
	}

	/** There is no world yet when the game starts. Some mods only prepare what they have for one, others trip over it. */
	private static void clientStarted(Minecraft client, BitSet mods) {
		withoutWorld(client, () -> Listeners.of(ClientLifecycleEvents.CLIENT_STARTED, mods).onClientStarted(client));
	}

	/** The menu comes before every world, and some mods get ready when it opens. What they want to show there has to wait. */
	private static void menuOpened(Minecraft client, MissedOpening opening) {
		Screen shown = client.screen;
		withoutWorld(client, () -> opening.ready(new TitleScreen()));
		if (client.screen != shown) client.setScreen(shown);
	}

	/** The game ticks many times before a world opens, and some mods get ready in the first of these ticks. */
	private static void firstTick(Minecraft client, BitSet mods) {
		withoutWorld(client, () -> {
			Listeners.of(ClientTickEvents.START_CLIENT_TICK, mods).onStartTick(client);
			Listeners.of(ClientTickEvents.END_CLIENT_TICK, mods).onEndTick(client);
		});
	}

	/** Lets something run as if the player had not joined yet. */
	private static void withoutWorld(Minecraft client, Runnable action) {
		ClientLevel level = client.level;
		LocalPlayer player = client.player;
		client.level = null;
		client.player = null;
		try {
			action.run();
		} finally {
			client.level = level;
			client.player = player;
		}
	}

	//? if >=1.21 {
	/** Fabric API for 1.21 and 1.21.2 lacks this event, and those versions share a jar with the next one. */
	private static void worldChanged(Minecraft client, BitSet mods) {
		try {
			Listeners.of(ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE, mods).afterWorldChange(client, client.level);
		} catch (NoClassDefFoundError missing) {
			// no mod can have asked for an event that is not there
		}
	}
	//?}

	/** Some mods fill what they need here while the world reads its data, which it does again after this. */
	private static void tellOrRetry(MinecraftServer server, int mod, Consumer<BitSet> telling) {
		BitSet only = new BitSet();
		only.set(mod);
		try {
			telling.accept(only);
		} catch (RuntimeException e) {
			LOG.info("{} hears about the open world again when it has read its data: {}", Gates.nameOf(mod), e.toString());
			tellLater(server, () -> {
				if (!MissedData.hasData(only)) MissedData.reload(server);
				telling.accept(only);
			});
		}
	}

	/** A world has its commands before it starts, and some mods prepare more than those there. The real ones come with {@link MissedData}. */
	private static void commands(MinecraftServer server, BitSet mods) {
		if (!Listeners.any(CommandRegistrationCallback.EVENT, mods)) return;
		//? if <1.19.3 {
		/*CommandBuildContext context = new CommandBuildContext(server.registryAccess());
		*///?} else if <26.4 {
		CommandBuildContext context = CommandBuildContext.simple(server.registryAccess(), server.getWorldData().enabledFeatures());
		//?} else {
		/*CommandBuildContext context = CommandBuildContext.simple(server.getWorldData().enabledFeatures());
		*///?}
		try {
			Listeners.of(CommandRegistrationCallback.EVENT, mods).register(new CommandDispatcher<>(), context, Commands.CommandSelection.INTEGRATED);
		} catch (RuntimeException e) {
			LOG.info("A new mod has no commands yet: {}", e.toString());
		}
	}

	private static void tell(MinecraftServer server, BitSet mods, Consumer<Object> missed, MissedOpening opening) {
		missed.accept(server.getScoreboard());
		OpenWorld.prepare(server, mods);
		commands(server, mods);
		Listeners.of(ServerLifecycleEvents.SERVER_STARTING, mods).onServerStarting(server);
		OpenWorld.withFiles(server, mods, () -> opening.run(server, server, () -> { }));
		for (ServerLevel level : server.getAllLevels()) {
			missed.accept(level);
			mods.stream().forEach(mod -> tellOrRetry(server, mod, only -> Listeners.of(ServerWorldEvents.LOAD, only).onWorldLoad(server, level)));
		}
		mods.stream().forEach(mod -> tellOrRetry(server, mod, only -> Listeners.of(ServerLifecycleEvents.SERVER_STARTED, only).onServerStarted(server)));
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Listeners.of(ServerPlayConnectionEvents.INIT, mods).onPlayInit(player.connection, server);
			Listeners.of(ServerPlayConnectionEvents.JOIN, mods).onPlayReady(player.connection, ServerPlayNetworking.getSender(player), server);
			opening.run(server.getPlayerList(), player, () -> { });
		}
	}
}
