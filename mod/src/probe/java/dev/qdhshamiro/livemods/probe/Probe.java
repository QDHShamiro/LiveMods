package dev.qdhshamiro.livemods.probe;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.minecraft.client.KeyMapping;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import org.lwjgl.glfw.GLFW;

/** An ordinary mod that knows nothing about LiveMods. It uses every part of the game once and counts what reaches it. */
public final class Probe implements ClientModInitializer {
	public static final String ID = "livemods-probe";
	public static final String COMMAND = "probe";
	public static final KeyMapping KEY = new KeyMapping("key.livemods-probe", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, KeyMapping.Category.MISC);

	public static volatile int ticks;
	public static volatile int frames;
	public static volatile int packets;
	public static volatile int joins;
	public static volatile int leaves;

	public record Ping() implements CustomPacketPayload {
		public static final Type<Ping> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ID, "ping"));
		public static final StreamCodec<FriendlyByteBuf, Ping> CODEC = StreamCodec.unit(new Ping());

		@Override
		public Type<Ping> type() {
			return TYPE;
		}
	}

	@Override
	public void onInitializeClient() {
		KeyBindingHelper.registerKeyBinding(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(client -> ticks++);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "hud"), (graphics, tick) -> frames++);
		PayloadTypeRegistry.playS2C().register(Ping.TYPE, Ping.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Ping.TYPE, (payload, context) -> packets++);
		ClientPlayConnectionEvents.JOIN.register((connection, sender, client) -> joins++);
		ClientPlayConnectionEvents.DISCONNECT.register((connection, client) -> leaves++);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
				dispatcher.register(ClientCommandManager.literal(COMMAND).executes(any -> 1)));
	}
}
