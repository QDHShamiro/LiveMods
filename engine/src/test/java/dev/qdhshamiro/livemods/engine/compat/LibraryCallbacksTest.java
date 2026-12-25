package dev.qdhshamiro.livemods.engine.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.fabricmc.loader.api.metadata.ModMetadata;

import de.maxhenkel.voicechat.plugins.PluginManager;
import glitchcore.event.EventManager;
import net.blay09.mods.balm.fabric.event.FabricBalmEvents;
import net.blay09.mods.balm.platform.event.internal.ArrayBackedEvent;
import team.creative.creativecore.CreativeCore;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.board.SwitchResult;
import dev.qdhshamiro.livemods.engine.boot.AlwaysOn;
import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import mini.game.Listener;
import mod.a.ModA;
import mod.b.ModB;

class LibraryCallbacksTest {
	private static final String A = "mod-a";
	private static Class<?> wrapping;

	@BeforeAll
	static void addsTheLibrary() throws IOException, ClassNotFoundException {
		assertNull(LiveEngine.problem());
		SwitchBoard.add(new Libraries(() -> null));
		Path jar = Files.createTempDirectory("a-library");
		AlwaysOn.MODS.joins("almanac");
		ModOwners.add(jar, (ModMetadata) Proxy.newProxyInstance(ModMetadata.class.getClassLoader(), new Class<?>[] {ModMetadata.class},
				(proxy, method, values) -> method.getName().equals("getId") ? "almanac" : null));
		wrapping = new InJar(jar.toUri().toURL()).loadClass(LibraryCallbacksTest.class.getPackageName() + ".Wrapping");
	}

	/** Loads the classes of {@code Wrapping} once more, as if they came from this jar. */
	private static final class InJar extends ClassLoader {
		private final ProtectionDomain domain;

		InJar(URL jar) {
			super(LibraryCallbacksTest.class.getClassLoader());
			domain = new ProtectionDomain(new CodeSource(jar, (Certificate[]) null), null);
		}

		@Override
		protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
			if (!name.contains(".compat.Wrapping")) return super.loadClass(name, resolve);
			Class<?> loaded = findLoadedClass(name);
			if (loaded != null) return loaded;
			try (InputStream file = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
				byte[] bytes = file.readAllBytes();
				return defineClass(name, bytes, 0, bytes.length, domain);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	}

	@AfterEach
	void allOn() {
		set(true);
	}

	@Test
	void aWrappedCallbackIsOfTheModInside() throws ReflectiveOperationException {
		List<Listener> mods = List.of(ModA.listener("shared a"), ModB.listener("shared b"));
		ArrayBackedEvent<Listener> event = new ArrayBackedEvent<>(new Listener[0], all -> log -> {
			for (Listener listener : all) listener.hear(log);
		});
		event.register("default", wrap("around", ModA.listener("a")));
		event.register("default", wrap("anonymous", ModA.listener("a, no name")));
		event.register("default", wrap("around", wrap("around", ModA.listener("a, twice"))));
		event.register("default", wrap("around", ModB.listener("b")));
		event.register("default", (Listener) wrapping.getMethod("shared", List.class).invoke(null, mods));
		List<String> all = List.of("a", "a, no name", "a, twice", "b", "shared a", "shared b");
		assertEquals(all, heard(event));
		set(false);
		assertEquals(List.of("b", "shared a", "shared b"), heard(event));
		set(true);
		assertEquals(all, heard(event));
	}

	@Test
	void eventsOfBalm() {
		ArrayBackedEvent<Listener> event = new ArrayBackedEvent<>(new Listener[0], all -> log -> {
			for (Listener listener : all) listener.hear(log);
		});
		event.register("default", ModA.listener("a"));
		event.register("default", ModB.listener("b"));
		set(false);
		assertEquals(List.of("b"), heard(event));
		set(true);
		assertEquals(List.of("a", "b"), heard(event));
	}

	@Test
	void theMapOfBalm() {
		FabricBalmEvents balm = new FabricBalmEvents();
		List<String> log = new ArrayList<>();
		balm.onEvent(Object.class, ModA.hearer("a", log));
		balm.onEvent(Object.class, ModB.hearer("b", log));
		balm.onTickEvent("player", "start", ModA.listener("a ticks"));
		balm.onTickEvent("player", "start", ModB.listener("b ticks"));
		set(false);
		log.clear();
		balm.fireEvent(new Object());
		balm.tick(log);
		assertEquals(List.of("b", "b ticks"), log);
		set(true);
		log.clear();
		balm.fireEvent(new Object());
		balm.tick(log);
		assertEquals(List.of("a", "b", "a ticks", "b ticks"), log);
	}

	@Test
	void eventsOfGlitchCoreAndVoiceChat() {
		List<String> log = new ArrayList<>();
		EventManager.addListener(ModA.hearer("a glitch", log));
		EventManager.addListener(ModB.hearer("b glitch", log));
		PluginManager voice = new PluginManager();
		voice.register(ModA.hearer("a event", log), ModA.hearer("a audio", log));
		voice.register(ModB.hearer("b event", log), ModB.hearer("b audio", log));
		set(false);
		EventManager.fire("event");
		voice.dispatchEvent("event");
		voice.onListenerAudio("packet");
		assertEquals(List.of("b glitch", "b event", "b audio"), log);
	}

	@Test
	void theRenderListOfCreativeCore() {
		List<String> log = new ArrayList<>();
		CreativeCore.LOADER.RENDER_START.add(ModA.worker(() -> log.add("a")));
		CreativeCore.LOADER.RENDER_START.add(() -> log.add("b"));
		set(false);
		CreativeCore.LOADER.RENDER_START.forEach(Runnable::run);
		set(true);
		CreativeCore.LOADER.RENDER_START.forEach(Runnable::run);
		assertEquals(List.of("b", "a", "b"), log);
	}

	private static Listener wrap(String how, Listener inner) throws ReflectiveOperationException {
		return (Listener) wrapping.getMethod(how, Listener.class).invoke(null, inner);
	}

	private static List<String> heard(ArrayBackedEvent<Listener> event) {
		List<String> log = new ArrayList<>();
		event.invoker().hear(log);
		return log;
	}

	private static void set(boolean on) {
		SwitchResult result = SwitchBoard.set(A, on);
		assertEquals(List.of(), result.problems());
	}
}
