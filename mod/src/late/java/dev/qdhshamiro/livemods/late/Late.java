package dev.qdhshamiro.livemods.late;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import org.lwjgl.glfw.GLFW;

/** An ordinary mod that comes into the running game. It wants what every mod gets when the game starts, and counts it. */
public final class Late implements ClientModInitializer {
	public static final String ID = "livemods-late";
	public static final String COMMAND = "late";
	public static final Identifier PICTURE = Identifier.fromNamespaceAndPath(ID, "textures/gui/late.png");
	public static final KeyMapping KEY = new KeyMapping("key.livemods-late", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, KeyMapping.Category.MISC);

	public static volatile int clientStarts;
	public static volatile int serverStarts;
	public static volatile int joins;
	public static volatile int chunks;
	public static volatile int entities;
	/** How often it was told to read its files, and found them. */
	public static volatile int reads;
	public static volatile int ticks;
	public static volatile int frames;
	/** Counted by the mixin in a class that has been in use for long. */
	public static volatile int mixinTicks;

	@Override
	public void onInitializeClient() {
		KeyBindingHelper.registerKeyBinding(KEY);
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> clientStarts++);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> serverStarts++);
		ClientPlayConnectionEvents.JOIN.register((connection, sender, client) -> joins++);
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> chunks++);
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> entities++);
		ClientTickEvents.END_CLIENT_TICK.register(client -> ticks++);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "hud"), (graphics, tick) -> frames++);
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloader(Identifier.fromNamespaceAndPath(ID, "files"), (ResourceManagerReloadListener) manager -> {
			if (manager.getResource(PICTURE).isPresent()) reads++;
		});
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
				dispatcher.register(ClientCommandManager.literal(COMMAND).executes(any -> 1)));
	}
}
