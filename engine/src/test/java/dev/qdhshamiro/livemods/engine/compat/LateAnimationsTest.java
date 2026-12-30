package dev.qdhshamiro.livemods.engine.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LateAnimationsTest {
	/** Named and built like the one in the library. */
	public static final class Factory {
		public static final Holder ANIMATION_DATA_FACTORY = new Holder();

		public static final class Holder {
			private static final List<Function<Player, String>> factories = new ArrayList<>();

			public void prepareAnimations(Player player, List<String> manager, Map<String, String> data) {
				for (Function<Player, String> factory : factories) {
					String animation = factory.apply(player);
					manager.add(animation);
					data.put(animation, player.name);
				}
			}
		}
	}

	private static class Avatar {
		private final List<String> playerAnimLib$animationManager = new ArrayList<>();
		private final Map<String, String> playerAnimLib$modAnimationData = new HashMap<>();
	}

	private static final class Player extends Avatar {
		final String name;

		Player(String name) {
			this.name = name;
			Factory.ANIMATION_DATA_FACTORY.prepareAnimations(this, animations(), data());
		}

		List<String> animations() {
			return ((Avatar) this).playerAnimLib$animationManager;
		}

		Map<String, String> data() {
			return ((Avatar) this).playerAnimLib$modAnimationData;
		}
	}

	@BeforeEach
	void fresh() {
		Factory.Holder.factories.clear();
	}

	@Test
	void playersThatAreThereGetOnlyTheNewAnimations() throws ReflectiveOperationException {
		Factory.Holder.factories.add(player -> "wave");
		Player anna = new Player("anna");
		LateAnimations part = new LateAnimations(Factory.class.getName(), () -> Stream.of(anna));
		part.starting(new BitSet());
		Factory.Holder.factories.add(player -> "attack");
		part.joined(new BitSet());
		assertEquals(List.of("wave", "attack"), anna.animations());
		assertEquals(Map.of("wave", "anna", "attack", "anna"), anna.data());
		assertEquals(List.of("wave", "attack"), new Player("ben").animations());
	}

	@Test
	void nothingHappensWithoutNewAnimationsOrTheLibrary() throws ReflectiveOperationException {
		Factory.Holder.factories.add(player -> "wave");
		Player anna = new Player("anna");
		for (String library : List.of(Factory.class.getName(), "not.there.Factory")) {
			LateAnimations part = new LateAnimations(library, () -> Stream.of(anna));
			part.starting(new BitSet());
			part.joined(new BitSet());
		}
		assertEquals(List.of("wave"), anna.animations());
	}
}
