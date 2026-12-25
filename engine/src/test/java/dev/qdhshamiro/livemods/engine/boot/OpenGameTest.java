package dev.qdhshamiro.livemods.engine.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

import mini.game.Named;
import mini.game.Safe;

class OpenGameTest {
	private static final int FLAGS = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL;

	static final class Closed {
		private final int number;

		private Closed() {
			this(3);
		}

		protected Closed(int number) {
			this.number = number;
		}

		private int number() {
			return number;
		}

		public final int more() {
			return number + 1;
		}

		/** Methods of the game have such names before 26.1. */
		int method_1() {
			return 1;
		}

		private int method_2() {
			return method_1() + 1;
		}

		private static int method_3() {
			return 3;
		}

		@Override
		public String toString() {
			return "closed" + number() + more() + method_2() + method_3();
		}
	}

	private record Point(int x, int y) {
	}

	private enum Kind {
		SMALL {
			@Override
			int size() {
				return 1;
			}
		};

		abstract int size();
	}

	private interface Hidden {
		private int method_4() {
			return 4;
		}

		default int four() {
			return method_4();
		}
	}

	/** Java checks the changed code when it takes it. */
	private static final class Fresh extends ClassLoader {
		private Fresh() {
			super(OpenGameTest.class.getClassLoader());
		}

		private Class<?> define(byte[] code) {
			return defineClass(null, code, 0, code.length);
		}
	}

	private static byte[] code(Class<?> type) throws IOException {
		try (InputStream file = type.getClassLoader().getResourceAsStream(type.getName().replace('.', '/') + ".class")) {
			return file.readAllBytes();
		}
	}

	private static ClassNode opened(Class<?> type) throws IOException {
		byte[] code = code(type);
		assertTrue(OpenGame.open(code));
		assertFalse(OpenGame.open(code), "nothing is left to do");
		ClassNode node = new ClassNode();
		new ClassReader(code).accept(node, 0);
		return node;
	}

	private static int flags(ClassNode node, String method) {
		return node.methods.stream().filter(each -> each.name.equals(method)).mapToInt(each -> each.access & FLAGS).reduce((a, b) -> a | b).orElseThrow();
	}

	@Test
	void opensWhatIsSafeToOpen() throws Exception {
		ClassNode node = opened(Closed.class);
		assertEquals(Opcodes.ACC_PUBLIC, node.access & FLAGS);
		assertEquals(Opcodes.ACC_PUBLIC, flags(node, "<init>"));
		assertEquals(Opcodes.ACC_PRIVATE, flags(node, "number"));
		assertEquals(Opcodes.ACC_PUBLIC, flags(node, "more"));
		assertEquals(Opcodes.ACC_PROTECTED, flags(node, "method_1"));
		assertEquals(Opcodes.ACC_PROTECTED, flags(node, "method_2"));
		assertEquals(Opcodes.ACC_PRIVATE, flags(node, "method_3"));
		assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, node.fields.get(0).access & FLAGS);
		ClassNode hidden = opened(Hidden.class);
		assertEquals(Opcodes.ACC_PUBLIC, hidden.access & FLAGS);
		assertEquals(Opcodes.ACC_PRIVATE, flags(hidden, "method_4"));

		byte[] code = code(Closed.class);
		OpenGame.open(code);
		assertEquals("closed3423", new Fresh().define(code).getConstructor().newInstance().toString());
	}

	@Test
	void recordsAndEnumsStayWhatTheyAre() throws Exception {
		assertEquals(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, opened(Point.class).access & FLAGS);
		byte[] code = code(Point.class);
		OpenGame.open(code);
		Class<?> point = new Fresh().define(code);
		assertTrue(point.isRecord());
		assertEquals(2, point.getRecordComponents().length);
		assertEquals(7, point.getMethod("y").invoke(point.getConstructor(int.class, int.class).newInstance(1, 7)));

		assertEquals(Opcodes.ACC_PRIVATE, flags(opened(Kind.class), "<init>"));
		assertEquals(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, opened(Kind.SMALL.getClass()).access & FLAGS);
	}

	@Test
	void theLoaderGivesOutOpenClasses() {
		assertFalse(Modifier.isFinal(Safe.class.getModifiers()));
		assertEquals(2, Safe.class.getConstructors().length);
		assertTrue(OpenGame.isOpen("mini/game/Safe"));
		assertTrue(Named.class.isInterface());
		assertTrue(OpenGame.isOpen("mini/game/Named"), "it was never closed");
		assertFalse(OpenGame.isOpen(OpenGameTest.class.getName().replace('.', '/')), "only the game");
	}
}
