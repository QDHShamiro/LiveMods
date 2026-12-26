package dev.qdhshamiro.livemods.menu;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

//? if >=26.3
//import com.mojang.blaze3d.Blaze3D;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import dev.qdhshamiro.livemods.engine.menu.Game;
import dev.qdhshamiro.livemods.engine.source.Kind;
import dev.qdhshamiro.livemods.restart.GameRestart;

/** Minecraft, as the menu sees it. */
public final class GameBridge implements Game {
	private final Minecraft client = Minecraft.getInstance();
	private final Path folder = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
	private final ResourcePacks resourcePacks = new ResourcePacks(client);
	private final Shaders shaders = new Shaders();

	@Override
	public Path folder() {
		return folder;
	}

	@Override
	public String version() {
		return SharedConstants.getCurrentVersion().id();
	}

	/** Always between two ticks, even if the caller is on the main thread already. */
	@Override
	public Executor main() {
		return client::schedule;
	}

	@Override
	public Executor background() {
		return Util.ioPool();
	}

	@Override
	public void browse(URI page) {
		//? if <26.3
		Util.getPlatform().openUri(page);
		//? else
		//Blaze3D.openUri(page);
	}

	@Override
	public void open(Path file) {
		//? if <1.21
		//Util.getPlatform().openFile(file.toFile());
		//? else if <26.3
		Util.getPlatform().openPath(file);
		//? else
		//Blaze3D.openPath(file);
	}

	@Override
	public String clipboard() {
		return client.keyboardHandler.getClipboard();
	}

	@Override
	public String server() {
		ServerData server = client.getCurrentServer();
		return server == null ? null : server.ip;
	}

	@Override
	public void tell(String text) {
		SystemToast.add(client.getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("LiveMods"), Component.literal(text));
	}

	@Override
	public void restart() {
		client.schedule(GameRestart::now);
	}

	@Override
	public String restartLabel() {
		return GameRestart.label();
	}

	@Override
	public List<Pack> packs(Kind kind) {
		return switch (kind) {
			case RESOURCE_PACK -> resourcePacks.all();
			case SHADER -> shaders.all();
			default -> List.of();
		};
	}

	@Override
	public boolean hasShaders() {
		return shaders.isThere();
	}

	@Override
	public void turn(Pack pack, boolean on) {
		if (pack.kind() == Kind.SHADER) shaders.turn(pack.id(), on);
		else resourcePacks.turn(pack.id(), on);
	}
}
