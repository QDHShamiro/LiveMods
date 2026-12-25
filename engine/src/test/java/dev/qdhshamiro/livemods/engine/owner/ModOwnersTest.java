package dev.qdhshamiro.livemods.engine.owner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import dev.qdhshamiro.livemods.engine.gate.Gates;
import mini.game.Badge;
import mini.game.Game;
import mini.game.Listener;
import mod.a.ModA;
import mod.b.ModB;

import dev.qdhshamiro.livemods.engine.util.WeakIdentityMap;

class ModOwnersTest {
	private static final int A = Gates.gateOf("mod-a");

	@Test
	void classesAndLambdasBelongToTheirJar() {
		assertEquals(A, ModOwners.of(ModA.class));
		assertEquals(A, ModOwners.ofObject(ModA.listener("a")));
		assertEquals(ModOwners.FIXED, ModOwners.of(ModOwners.class));
		assertEquals(ModOwners.UNKNOWN, ModOwners.of(Game.class));
	}

	/** Mod A hands over a list, which could be from anybody. */
	@Test
	void whoMakesItOwnsIt() {
		List<String> thing = ModA.hand(new ArrayList<>(), ModOwners::remember);
		assertEquals(A, ModOwners.ofObject(thing));
		Gates.set("mod-a", false);
		assertFalse(ModOwners.isOn(thing));
		assertTrue(ModOwners.isOn(new ArrayList<>()));
		Gates.set("mod-a", true);
		assertTrue(ModOwners.isOn(thing));
	}

	/** Mod A wraps a method of the game. What the game does in there is still the game's. */
	@Test
	void workOfTheGameStaysWithTheGame() {
		assertEquals(ModOwners.UNKNOWN, ModA.call(() -> new Game().ask(ModOwners::ofCaller)));
	}

	/** A key of the game is in the list of all keys before its constructor is through. */
	@Test
	void whoCallsTheConstructorOwnsIt() {
		assertEquals(A, ModOwners.ofObject(ModA.badge(ModOwners::rememberNew)));
		assertEquals(ModOwners.UNKNOWN, ModOwners.ofObject(ModA.badge(ModOwners::remember)));
		assertEquals(ModOwners.UNKNOWN, ModOwners.ofObject(new Badge(ModOwners::rememberNew)));
	}

	/** Mod B is a library. What mod A lets it do belongs to mod A. */
	@Test
	void librariesWorkForOthers() {
		Supplier<Integer> library = ModB.helper(ModOwners::ofCaller);
		assertEquals(A, ModA.call(library));
		assertEquals(Gates.gateOf("mod-b"), library.get());
		assertEquals(Gates.gateOf("mod-b"), ModA.call(() -> new Game().ask(library)));
	}

	/** Nobody may keep them alive or call their equals. */
	@Test
	void forgottenListenersAreCollected() throws InterruptedException {
		WeakIdentityMap<Integer> map = new WeakIdentityMap<>();
		List<Object> kept = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			Object listener = Proxy.newProxyInstance(Game.class.getClassLoader(), new Class<?>[] {Listener.class}, (proxy, method, args) -> {
				throw new AssertionError(method);
			});
			map.put(listener, i);
			if (i == 7) kept.add(listener);
		}
		for (int i = 0; i < 100 && map.size() > 2; i++) {
			System.gc();
			Thread.sleep(10);
			map.put(ModOwnersTest.class, 1);
		}
		assertEquals(2, map.size());
		assertEquals(7, map.get(kept.get(0)));
		assertNull(map.get(new Object()));
	}
}
