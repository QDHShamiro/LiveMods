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
//? if >=1.21.6
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
//? if <1.21.4 {
/*import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
*///?} else if <1.21.6 {
/*import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;
*///?} else {
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
//?}
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
//? if >=1.21.9 {
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
//?} else {
/*import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
*///?}

import net.minecraft.core.Registry;
//? if >=1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.21.2
import net.minecraft.core.registries.Registries;
//? if >=1.21.2
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
//? if >=1.21.6
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
//? if >=1.21.9
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
//? else
//import net.minecraft.server.packs.resources.ResourceManager;

/** An ordinary mod that comes into the running game. It wants what every mod gets when the game starts, and counts it. */
public final class Late implements ClientModInitializer {
	public static final String ID = "livemods-late";
	public static final String COMMAND = "late";
	public static final Identifier PICTURE = id("textures/gui/late.png");
	public static final KeyMapping KEY = new KeyMapping("key.livemods-late", InputConstants.KEY_F8, KeyMapping.Category.MISC);

	/** The game only takes these while it starts. */
	public static Item thing;
	public static volatile int clientStarts;
	/** Only counts after its first tick, no world is there before that. */
	public static volatile int serverStarts;
	public static volatile int joins;
	public static volatile int chunks;
	public static volatile int entities;
	/** How often it was told to read its files, and found them. */
	public static volatile int reads;
	public static volatile int ticks;
	public static volatile int frames;
	/** Those who draw things into menus. */
	public static volatile int renderers;
	/** Counted by the mixin in a class that has been in use for long. */
	public static volatile int mixinTicks;
	/** Whether every tick of the game or of its world fails. */
	public static volatile boolean failsGame;
	public static volatile boolean failsWorld;
	/** For the test of the rescue: what it does wrong some ticks into a world, {@code halt} or {@code hang}. */
	private static final String BREAK = System.getProperty("livemods.test.break");
	private static final int BREAK_AFTER = 40;
	private static int calmTicks;

	private static Identifier id(String path) {
		//? if >=1.21
		return Identifier.fromNamespaceAndPath(ID, path);
		//? else
		//return new Identifier(ID, path);
	}

	private static Item thing(Identifier name) {
		//? if >=1.21.2
		return new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, name)));
		//? else
		//return new Item(new Item.Properties());
	}

	private static void breakTheGame(Minecraft client) {
		// behind a loading screen the game may stand still much longer
		if (client.level == null || client.getOverlay() != null || ++calmTicks != BREAK_AFTER) return;
		if (BREAK.equals("halt")) Runtime.getRuntime().halt(1);
		hang();
	}

	private static void fail(boolean wanted) {
		if (wanted) throw new IllegalStateException("livemods-late fails on purpose");
	}

	private static void hang() {
		while (true) {
			try {
				Thread.sleep(1000);
			} catch (InterruptedException e) {
				// standing still is what it is here for
			}
		}
	}

	//? if >=1.21.6 {
	private static GuiSkinRenderer counted(GuiSkinRenderer renderer) {
		renderers++;
		return renderer;
	}
	//?}

	@Override
	public void onInitializeClient() {
		//? if >=1.19.3
		thing = Registry.register(BuiltInRegistries.ITEM, id("thing"), thing(id("thing")));
		//? else
		//thing = Registry.register(Registry.ITEM, id("thing"), thing(id("thing")));
		KeyBindingHelper.registerKeyBinding(KEY);
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			if (client.level == null && client.player == null) clientStarts++;
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (ticks > 0) serverStarts++;
		});
		ClientPlayConnectionEvents.JOIN.register((connection, sender, client) -> joins++);
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> chunks++);
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> entities++);
		ClientTickEvents.END_CLIENT_TICK.register(client -> ticks++);
		ClientTickEvents.END_CLIENT_TICK.register(client -> fail(failsGame));
		ServerTickEvents.END_SERVER_TICK.register(server -> fail(failsWorld));
		if (BREAK != null) ClientTickEvents.END_CLIENT_TICK.register(Late::breakTheGame);
		//? if <1.21.4
		//HudRenderCallback.EVENT.register((graphics, tick) -> frames++);
		//? else if <1.21.6
		//HudLayerRegistrationCallback.EVENT.register(layers -> layers.addLayer(IdentifiedLayer.of(id("hud"), (graphics, tick) -> frames++)));
		//? else if <26.4
		HudElementRegistry.addLast(id("hud"), (graphics, tick) -> frames++);
		//? else
		//HudElementRegistry.addLast(id("hud"), graphics -> frames++);
		//? if >=1.21.6 <26.1
		SpecialGuiElementRegistry.register(context -> counted(new GuiSkinRenderer(context.vertexConsumers())));
		//? if >=26.1 <26.2
		//SpecialGuiElementRegistry.register(context -> counted(new GuiSkinRenderer(context.bufferSource())));
		//? if >=26.2
		//SpecialGuiElementRegistry.register(context -> counted(new GuiSkinRenderer()));
		//? if >=1.21.9 {
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloader(id("files"), (ResourceManagerReloadListener) manager -> {
			if (manager.getResource(PICTURE).isPresent()) reads++;
		});
		//?} else {
		/*ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public Identifier getFabricId() {
				return id("files");
			}

			@Override
			public void onResourceManagerReload(ResourceManager manager) {
				if (manager.getResource(PICTURE).isPresent()) reads++;
			}
		});
		*///?}
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
				dispatcher.register(ClientCommandManager.literal(COMMAND).executes(any -> 1)));
	}
}
