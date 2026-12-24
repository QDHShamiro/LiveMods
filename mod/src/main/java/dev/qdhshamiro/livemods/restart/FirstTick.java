package dev.qdhshamiro.livemods.restart;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.logging.LogUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

import org.slf4j.Logger;

import dev.qdhshamiro.livemods.LiveMods;
import dev.qdhshamiro.livemods.engine.restart.QuickRestart;

/** When the loading screen is gone all mods are ready, so now they can be off again. */
public final class FirstTick implements ClientTickEvents.EndTick {
	private static final Logger LOG = LogUtils.getLogger();
	private boolean done;

	@Override
	public void onEndTick(Minecraft client) {
		if (done || client.getOverlay() != null) return;
		done = true;
		Optional<QuickRestart.Result> restart = Optional.empty();
		List<String> problems = new ArrayList<>();
		try {
			GameRestart.helper().ready();
			restart = GameRestart.helper().takeResult();
		} catch (IOException e) {
			problems.add(e.toString());
		}
		boolean rescued = restart.map(QuickRestart.Result::rescued).orElse(false);
		restart.ifPresent(result -> problems.addAll(result.problems()));
		problems.addAll(LiveMods.changes().started(rescued));
		problems.forEach(problem -> LOG.warn("After the start: {}", problem));
		if (rescued) {
			say(client, "The game crashed with your last change, so it was taken back.");
		} else if (!problems.isEmpty()) {
			say(client, "Not everything worked, see the log: " + problems.get(0));
		}
	}

	private static void say(Minecraft client, String text) {
		SystemToast.add(client.getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("LiveMods"), Component.literal(text));
	}
}
