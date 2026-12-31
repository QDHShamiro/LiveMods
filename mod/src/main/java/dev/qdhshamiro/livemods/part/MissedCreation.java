package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

//? if >=1.21.4
import net.minecraft.client.ClientBootstrap;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.GameRenderer;
//? if >=1.21.3
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
//? if >=1.21.3 {
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WorldBorderRenderer;
//?}
//? if <26.2
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureManager;
//? if >=1.21.3
import net.minecraft.client.resources.MapTextureManager;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
//? if >=1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=26.4
//import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.network.Connection;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.20 {
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.RegistryDataLoader;
//?}
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.serialization.Codec;

import dev.qdhshamiro.livemods.engine.boost.LateObjects;
import dev.qdhshamiro.livemods.engine.boost.MissedBoot;
import dev.qdhshamiro.livemods.engine.boost.MissedOpening;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.mixin.ServerStorageAccess;

/** The big parts of the game were created without the new mods. What those wanted to do then, they do now. */
public final class MissedCreation extends LatePart {
	/** The loading screen of the start is over, and everybody who waits for it can go on at once. */
	private static final ReloadInstance LOADED = new ReloadInstance() {
		@Override
		public CompletableFuture<?> done() {
			return CompletableFuture.completedFuture(null);
		}

		@Override
		public float getActualProgress() {
			return 1;
		}
	};

	private static GameConfig config;
	private static EntityRendererProvider.Context renderers;

	/** What the launcher has said about the player, the window and the folders. */
	public static void startedWith(GameConfig start) {
		config = start;
	}

	/** What everything that draws an animal or a player has got when it was created the last time. */
	public static void drawnWith(EntityRendererProvider.Context context) {
		renderers = context;
	}

	/** Has to run before the first mod joins. Without a game, like in a test, nothing is there to be finished. */
	public static void prepare() {
		LateObjects.know(MissedCreation::holders, Options.class, PackRepository.class, ReloadableResourceManager.class, Window.class, RenderSystem.class, MouseHandler.class, KeyboardHandler.class, TextureManager.class);
		//? if >=1.21.3
		LateObjects.know(MissedCreation::holders, MapTextureManager.class);
		LateObjects.know(MissedCreation::holders, SoundManager.class, EntityRenderDispatcher.class, ParticleEngine.class, GameRenderer.class, LevelRenderer.class, Gui.class, Minecraft.class);
		//? if >=1.21.3
		LateObjects.know(MissedCreation::holders, SkyRenderer.class, CloudRenderer.class, WorldBorderRenderer.class, WeatherEffectRenderer.class);
		LateObjects.know(MissedCreation::holders, SoundEngine.class);
		LateObjects.knowCall(RenderSystem.class, "initRenderer");
		//? if >=26.1 {
		/*LateObjects.knowStep(Options.class, "load");
		LateObjects.knowEndless(Minecraft.class, "run");
		*///?} else {
		LateObjects.knowStep(Options.class, "method_1636"); // load, under the name it has in a real game
		LateObjects.knowEndless(Minecraft.class, "method_1514"); // run
		//?}
		LiveLoader.knowWorld(() -> Minecraft.getInstance() != null && Minecraft.getInstance().level != null);
		LateObjects.knowPassing(Level.class, ServerLevel.class, ClientLevel.class, ServerScoreboard.class); // MissedStart tells them
		//? if >=1.20
		LateObjects.knowLast(RegistryDataLoader.class, VanillaRegistries.class);
		//? if >=1.21.4 {
		MissedBoot.know(Bootstrap.class, ClientBootstrap.class);
		//?} else {
		/*MissedBoot.know(Bootstrap.class);
		*///?}
		//? if >=1.19.3
		MissedBoot.knowLists(BuiltInRegistries.class);
		//? if >=26.4
		//MissedBoot.knowLists(BuiltInClientRegistries.class);
		LateObjects.knowWorker(Codec.class);
		MissedOpening.knowReady(Minecraft.class);
		MissedOpening.know(Minecraft.class, ClientLevel.class, ClientLevel.class);
		MissedOpening.know(PlayerList.class, ServerPlayer.class, Connection.class, ServerPlayer.class);
		MissedOpening.knowMenu(TitleScreen.class, "init");
		MissedOpening.knowMenu(TitleScreen.class, "method_25426");
		// the name in the running game, before 26.1 it is the one of Fabric
		MissedOpening.knowOwn(MinecraftServer.class, "loadLevel");
		MissedOpening.knowOwn(MinecraftServer.class, "method_3735");
		//? if <26.2
		LateObjects.value(MultiBufferSource.BufferSource.class, () -> Minecraft.getInstance().renderBuffers().bufferSource());
		LateObjects.value(ReloadInstance.class, () -> LOADED);
		LateObjects.value(EntityRendererProvider.Context.class, () -> renderers);
		LateObjects.value(GameConfig.class, () -> config);
		LateObjects.given(ChunkMap.class, LevelStorageAccess.class, () -> ((ServerStorageAccess) Minecraft.getInstance().getSingleplayerServer()).livemods$storage());
		LateObjects.given(ChunkMap.class, boolean.class, () -> Minecraft.getInstance().getSingleplayerServer().forceSynchronousWrites());
	}

	private static Stream<?> holders() {
		Minecraft client = Minecraft.getInstance();
		return client == null ? Stream.empty() : Stream.of(client, client.getSingleplayerServer(), client.levelRenderer, client.getSoundManager());
	}

	@Override
	public String name() {
		return "creation";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		try {
			LiveLoader.whileStarting(() -> LateObjects.run(mods));
		} finally {
			KeyPart.addNew();
		}
	}
}
