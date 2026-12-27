package dev.qdhshamiro.livemods.engine.load;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

class RenamerTest {
	@TempDir
	Path temp;

	/** A class with one method that loads these strings. */
	private static byte[] type(String name, String... strings) {
		ClassNode node = new ClassNode();
		node.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
		MethodNode method = new MethodNode(Opcodes.ACC_STATIC, "names", "()V", null, null);
		for (String text : strings) {
			method.visitLdcInsn(text);
			method.visitInsn(Opcodes.POP);
		}
		method.visitInsn(Opcodes.RETURN);
		method.visitMaxs(1, 0);
		node.methods.add(method);
		ClassWriter writer = new ClassWriter(0);
		node.accept(writer);
		return writer.toByteArray();
	}

	private static List<Object> strings(byte[] code) {
		ClassNode node = new ClassNode();
		new ClassReader(code).accept(node, 0);
		return java.util.Arrays.stream(node.methods.get(0).instructions.toArray()).filter(LdcInsnNode.class::isInstance).map(load -> ((LdcInsnNode) load).cst).toList();
	}

	private static byte[] jar(Map<String, byte[]> files) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(bytes)) {
			for (Map.Entry<String, byte[]> file : files.entrySet()) {
				out.putNextEntry(new ZipEntry(file.getKey()));
				out.write(file.getValue());
			}
		}
		return bytes.toByteArray();
	}

	private static Map<String, byte[]> files(byte[] jar) throws IOException {
		Map<String, byte[]> files = new LinkedHashMap<>();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) files.put(entry.getName(), in.readAllBytes());
		}
		return files;
	}

	private static byte[] text(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static String read(Map<String, byte[]> files, String name) {
		return new String(files.get(name), StandardCharsets.UTF_8);
	}

	@Test
	void everythingThatNamesAClassFollows() throws IOException {
		byte[] library = jar(Map.of("lib/Tool.class", type("lib/Tool")));
		Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("a/b/C.class", type("a/b/C", "a.b.C", "a/b/C$Inner", "La/b/C;", "a.b.C is not only a name"));
		files.put("a/b/C$Inner.class", type("a/b/C$Inner"));
		files.put("a/m/M.class", type("a/m/M"));
		files.put("META-INF/services/a.b.C", text("a.b.C$Inner\n"));
		files.put("META-INF/SIGN.SF", text("signed"));
		files.put("META-INF/jars/lib.jar", library);
		files.put("fabric.mod.json", text("{\"id\": \"x\", \"entrypoints\": {\"main\": [\"a.b.C::start\"]}, \"mixins\": [\"x.mixins.json\"]}"));
		files.put("x.mixins.json", text("{\"package\": \"a.m\", \"mixins\": [\"M\"], \"refmap\": \"x.refmap.json\"}"));
		files.put("x.refmap.json", text("{\"mappings\": {\"a/m/M\": {\"go\": \"La/b/C;go()V\"}}}"));
		files.put("assets/x/a.txt", text("a.b.C"));
		Path from = Files.write(temp.resolve("x.jar"), jar(files));
		Path to = temp.resolve("y.jar");

		Renamer.rename(from, to, 7, true, inner -> false, Map.of());
		Map<String, byte[]> renamed = files(Files.readAllBytes(to));

		assertEquals(List.of("a.b.C$lm7", "a/b/C$lm7$Inner", "La/b/C$lm7;", "a.b.C is not only a name"), strings(renamed.get("a/b/C$lm7.class")));
		assertTrue(renamed.containsKey("a/b/C$lm7$Inner.class"));
		assertEquals("a.b.C$lm7$Inner\n", read(renamed, "META-INF/services/a.b.C$lm7"));
		assertTrue(!renamed.containsKey("META-INF/SIGN.SF") && !renamed.containsKey("a/b/C.class"));
		assertTrue(read(renamed, "fabric.mod.json").contains("a.b.C$lm7::start"), read(renamed, "fabric.mod.json"));
		assertTrue(read(renamed, "fabric.mod.json").contains("x.mixins.lm7.json"), read(renamed, "fabric.mod.json"));
		assertTrue(read(renamed, "x.mixins.lm7.json").contains("M$lm7"), read(renamed, "x.mixins.lm7.json"));
		assertTrue(read(renamed, "x.mixins.lm7.json").contains("x.refmap.lm7.json"));
		assertTrue(read(renamed, "x.refmap.lm7.json").contains("La/b/C$lm7;go()V"), read(renamed, "x.refmap.lm7.json"));
		assertTrue(read(renamed, "x.refmap.lm7.json").contains("a/m/M$lm7"));
		assertArrayEquals(library, renamed.get("META-INF/jars/lib.jar"), "shared with what runs");
		assertArrayEquals(files.get("assets/x/a.txt"), renamed.get("assets/x/a.txt"));

		Renamer.rename(from, to, 8, true, inner -> true, Map.of());
		assertTrue(files(files(Files.readAllBytes(to)).get("META-INF/jars/lib.jar")).containsKey("lib/Tool$lm8.class"));
	}

	/** Native code looks for its class by name, so it would not find a renamed one. */
	@Test
	void nativeCodeStaysAsItIs() throws IOException {
		ClassWriter code = new ClassWriter(0);
		code.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "a/Sound", null, "java/lang/Object", null);
		code.visitMethod(Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE, "play", "()V", null, null).visitEnd();
		Path from = Files.write(temp.resolve("n.jar"), jar(Map.of("a/Sound.class", code.toByteArray())));
		assertThrows(IOException.class, () -> Renamer.rename(from, temp.resolve("m.jar"), 2, true, inner -> false, Map.of()));
	}
}
