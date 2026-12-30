package dev.qdhshamiro.livemods.engine.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.LateObjects;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

/**
 * Player Animation Library asks other mods for their animations when a player comes into the world. The players that are
 * there already get the ones of new mods here.
 */
public final class LateAnimations implements SwitchBoard.Part {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");

	private final String library;
	private final Supplier<Stream<?>> players;
	/** What the library asked before the new mods started, null if it is not running. */
	private List<Object> known;

	/** @param players the ones the player can see right now */
	public LateAnimations(Supplier<Stream<?>> players) {
		this("com.zigythebird.playeranim.api.PlayerAnimationFactory", players);
	}

	LateAnimations(String library, Supplier<Stream<?>> players) {
		this.library = library;
		this.players = players;
	}

	@Override
	public String name() {
		return "animations";
	}

	@Override
	public void starting(BitSet gates) throws ReflectiveOperationException {
		known = null;
		if (!Libraries.runs(library + "#", gates)) return;
		try {
			known = new ArrayList<>(factories(holder()));
		} catch (NoSuchFieldException otherVersion) {
			LOG.warn("{} has changed, players that are there already get no new animations", library);
		}
	}

	@Override
	public void joined(BitSet gates) throws ReflectiveOperationException {
		if (known == null) return;
		Object holder = holder();
		List<Object> factories = factories(holder);
		List<Object> all = new ArrayList<>(factories);
		List<Object> added = all.stream().filter(each -> known.stream().noneMatch(old -> old == each)).toList();
		known = null;
		if (added.isEmpty()) return;
		Method prepare = Arrays.stream(holder.getClass().getMethods()).filter(method -> method.getName().equals("prepareAnimations")).findFirst().orElseThrow(NoSuchMethodException::new);
		prepare.setAccessible(true);
		// looking at the fields can prepare them, and then the library asks everybody by itself
		List<Object[]> old = new ArrayList<>();
		replace(factories, all.stream().filter(each -> !added.contains(each)).toList());
		try {
			for (Object player : players.get().toList()) {
				old.add(new Object[] {player, LateObjects.read(player, "playerAnimLib$animationManager"), LateObjects.read(player, "playerAnimLib$modAnimationData")});
			}
			replace(factories, added);
			for (Object[] each : old) prepare.invoke(holder, each);
		} catch (InvocationTargetException e) {
			throw new IllegalStateException("New animations do not start", e.getCause());
		} finally {
			replace(factories, all);
		}
	}

	private static void replace(List<Object> list, List<Object> content) {
		list.clear();
		list.addAll(content);
	}

	private Object holder() throws ReflectiveOperationException {
		return Class.forName(library).getField("ANIMATION_DATA_FACTORY").get(null);
	}

	@SuppressWarnings("unchecked")
	private static List<Object> factories(Object holder) throws ReflectiveOperationException {
		Field factories = holder.getClass().getDeclaredField("factories");
		factories.setAccessible(true);
		return (List<Object>) factories.get(null);
	}
}
