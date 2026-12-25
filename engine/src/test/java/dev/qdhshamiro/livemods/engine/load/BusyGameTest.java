package dev.qdhshamiro.livemods.engine.load;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.util.Annotations;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.boost.Boost;
import dev.qdhshamiro.livemods.engine.boot.LiveEngine;
import mini.game.Person;
import mini.game.Porch;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** Mods join while other threads load classes all the time. Both sides need the same locks. */
class BusyGameTest {
	private static final String CROWD = "mini/crowd/C";
	private static final String PERSON = "mini/game/Person";
	private static final int MODS = 3;
	/** Every mod needs its own part of the crowd. */
	private static final int PART = 1000;
	private static final int PEOPLE = PART * MODS;
	/** Every mod changes each of these. */
	private static final int CHANGED = 30;

	@TempDir(cleanup = CleanupMode.NEVER)
	static Path game;

	@Test
	void nobodyWaitsForever() throws Exception {
		assertNull(LiveEngine.problem());
		assertEquals("a porch", new Porch(1).title());
		assertEquals("somebody", new Person().name());
		FabricLauncherBase.getLauncher().addToClassPath(crowd());
		Boost.start(game);
		LiveLoader loader = new LiveLoader(game);
		for (int i = 0; i < MODS; i++) join(loader, i);

		check("!".repeat(MODS));
		for (int i = 0; i < MODS; i++) SwitchBoard.set("mod-k" + i, false);
		check("");
	}

	private static void join(LiveLoader loader, int number) throws Exception {
		NewMods found = loader.look(List.of(mod(number)));
		List<Integer> order = new ArrayList<>(IntStream.range(number * PART, (number + 1) * PART).boxed().toList());
		Collections.shuffle(order, new Random(7));
		AtomicInteger next = new AtomicInteger();
		AtomicBoolean isIn = new AtomicBoolean();
		List<FutureTask<Void>> others = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			others.add(start(() -> {
				for (int one = next.getAndIncrement(); one < PART && !isIn.get(); one = next.getAndIncrement()) {
					assertNotNull(person(order.get(one)).name());
					Thread.sleep(one < PART / 2 ? 1 : 20); // they must not run out of classes
				}
				return null;
			}));
		}
		while (next.get() < 20) Thread.sleep(1);
		Joined joined = finish(start(() -> loader.join(found)));
		int seen = next.get();
		isIn.set(true);
		for (FutureTask<Void> other : others) finish(other);
		System.out.println("INFO " + joined.on() + " joined in " + joined.nanos() / 1_000_000 + " ms, meanwhile " + seen + " classes were loaded");
		assertEquals(List.of(), joined.problems());
		assertEquals(found.ids(), joined.on());
		assertTrue(seen < PART, "the others were done too early, this proves nothing");
	}

	private static void check(String added) throws Exception {
		for (int i = 0; i < PEOPLE; i++) assertEquals("c" + i + (i % CHANGED == 0 ? added : ""), person(i).name());
	}

	private static Person person(int number) throws ReflectiveOperationException {
		return (Person) Class.forName((CROWD + number).replace('/', '.')).getConstructor().newInstance();
	}

	private static <T> FutureTask<T> start(Callable<T> work) {
		FutureTask<T> task = new FutureTask<>(work);
		Thread thread = new Thread(task, "busy");
		thread.setDaemon(true);
		thread.start();
		return task;
	}

	private static <T> T finish(FutureTask<T> task) throws Exception {
		try {
			return task.get(30, TimeUnit.SECONDS);
		} catch (ExecutionException e) {
			throw e.getCause() instanceof Exception problem ? problem : e;
		} catch (TimeoutException e) {
			AssertionError stuck = new AssertionError("Nobody goes on");
			Thread.getAllStackTraces().forEach((thread, code) -> {
				if (!thread.getName().equals("busy")) return;
				Throwable where = new Throwable(thread.getState().toString());
				where.setStackTrace(Arrays.copyOf(code, Math.min(code.length, 40)));
				stuck.addSuppressed(where);
			});
			throw stuck;
		}
	}

	private static byte[] text(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static Path jar(String name, Map<String, byte[]> files) throws IOException {
		Path jar = Files.createDirectories(game.resolve("mods")).resolve(name + ".jar");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			for (Map.Entry<String, byte[]> file : files.entrySet()) {
				out.putNextEntry(new ZipEntry(file.getKey()));
				out.write(file.getValue());
			}
		}
		return jar;
	}

	private static Path crowd() throws IOException {
		Map<String, byte[]> files = new HashMap<>();
		for (int i = 0; i < PEOPLE; i++) {
			ClassWriter writer = new ClassWriter(0);
			writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, CROWD + i, null, PERSON, null);
			var create = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
			create.visitVarInsn(Opcodes.ALOAD, 0);
			create.visitMethodInsn(Opcodes.INVOKESPECIAL, PERSON, "<init>", "()V", false);
			create.visitInsn(Opcodes.RETURN);
			create.visitMaxs(1, 1);
			var name = writer.visitMethod(Opcodes.ACC_PUBLIC, "name", "()Ljava/lang/String;", null, null);
			name.visitLdcInsn("c" + i);
			name.visitInsn(Opcodes.ARETURN);
			name.visitMaxs(1, 1);
			files.put(CROWD + i + ".class", writer.toByteArray());
		}
		return jar("crowd", files);
	}

	private static Path mod(int number) throws IOException {
		String id = "mod-k" + number;
		String folder = "mod/k" + number + "/mixin/";
		return jar(id, Map.of(
				folder + "PersonMixin.class", mixin("PersonMixin", number),
				folder + "PorchMixin.class", mixin("PorchMixin", number),
				id + ".mixins.json", text("{\"required\": true, \"package\": \"mod.k" + number + ".mixin\", \"compatibilityLevel\": \"JAVA_17\", \"mixins\": [\"PersonMixin\", \"PorchMixin\"]}"),
				"fabric.mod.json", text("{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"1.0.0\", \"mixins\": [\"" + id + ".mixins.json\"]}")));
	}

	/** Every mod gets its own copy with its own part of the crowd. */
	private static byte[] mixin(String name, int number) throws IOException {
		ClassNode node = new ClassNode();
		new ClassReader(Files.readAllBytes(Path.of(System.getProperty("mini.live")).resolve("mod/k/mixin/" + name + ".class"))).accept(new ClassRemapper(node, new Remapper() {
			@Override
			public String map(String type) {
				return type.replace("mod/k/", "mod/k" + number + "/");
			}
		}), 0);
		if (name.equals("PersonMixin")) {
			List<String> targets = IntStream.range(0, PEOPLE).filter(i -> i % CHANGED == 0).mapToObj(i -> (CROWD + i).replace('/', '.')).toList();
			Annotations.setValue(Annotations.getInvisible(node, Mixin.class), "targets", new ArrayList<>(targets));
		}
		for (MethodNode method : node.methods) {
			if (method.name.equals("meet")) meetMany(method, number * PART);
		}
		ClassWriter writer = new ClassWriter(0);
		node.accept(writer);
		return writer.toByteArray();
	}

	private static void meetMany(MethodNode method, int first) {
		method.instructions.clear();
		method.localVariables = null;
		for (int i = first; i < first + PART; i++) {
			Label other = new Label();
			method.visitVarInsn(Opcodes.ILOAD, 1);
			method.visitIntInsn(Opcodes.SIPUSH, i);
			method.visitJumpInsn(Opcodes.IF_ICMPNE, other);
			method.visitTypeInsn(Opcodes.NEW, CROWD + i);
			method.visitInsn(Opcodes.DUP);
			method.visitMethodInsn(Opcodes.INVOKESPECIAL, CROWD + i, "<init>", "()V", false);
			method.visitInsn(Opcodes.ARETURN);
			method.visitLabel(other);
			method.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
		}
		method.visitInsn(Opcodes.ACONST_NULL);
		method.visitInsn(Opcodes.ARETURN);
		method.maxStack = 2;
	}
}
