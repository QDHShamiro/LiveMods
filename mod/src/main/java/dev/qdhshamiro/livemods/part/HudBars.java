package dev.qdhshamiro.livemods.part;

//? if >=1.21.6 {
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.StatusBarHeightProvider;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * How high the bars above the hotbar are, hearts and food and those of mods. Fabric API adds that up once after the start
 * of the game, with a mod that joins later it has to do so again.
 */
public final class HudBars {
	/** What moves an element of the game out of the way right now. */
	private static final Map<Identifier, Function<HudElement, HudElement>> MOVES = new ConcurrentHashMap<>();

	/** The height that a mod has set, only as long as it is on. */
	private record Bar(int gate, StatusBarHeightProvider on, StatusBarHeightProvider off) implements StatusBarHeightProvider {
		@Override
		public int getStatusBarHeight(Player player) {
			return (Gates.on(gate) ? on : off).getStatusBarHeight(player);
		}
	}

	private HudBars() {
	}

	/** @return whether a mod joins that may still set its heights */
	public static boolean isLate() {
		Minecraft client = Minecraft.getInstance();
		return client != null && client.isSameThread() && LiveLoader.isStarting();
	}

	/** @param before what was there under this name, may be null */
	public static StatusBarHeightProvider added(StatusBarHeightProvider height, StatusBarHeightProvider before) {
		int gate = ModOwners.ofObject(ModOwners.remember(height));
		return gate < 0 ? height : new Bar(gate, height, before == null ? player -> 0 : before);
	}

	/** Has its turn before everything is added up. The names of a replaced mod are not on the HUD any more. */
	public static void start(Map<Identifier, StatusBarHeightProvider> heights) {
		heights.values().removeIf(height -> height instanceof Bar bar && Gates.isRetired(bar.gate));
		MOVES.replaceAll((id, old) -> Function.identity());
	}

	/** @return whether this element is moved for the first time, with {@link #moving} */
	public static boolean moves(Identifier id, Function<HudElement, HudElement> move) {
		return MOVES.put(id, move) == null;
	}

	public static Function<HudElement, HudElement> moving(Identifier id) {
		//? if <26.4
		return element -> (graphics, tick) -> MOVES.get(id).apply(element).render(graphics, tick);
		//? else
		//return element -> graphics -> MOVES.get(id).apply(element).extractRenderState(graphics);
	}
}
//?}
