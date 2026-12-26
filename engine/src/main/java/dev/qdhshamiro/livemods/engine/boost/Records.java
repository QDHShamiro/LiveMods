package dev.qdhshamiro.livemods.engine.boost;

import java.util.Set;

import org.objectweb.asm.ClassReader;

/** When Java before 22 shows the code of a record, it still counts annotations that it has left out. Nobody can read that. */
final class Records {
	/** All that Java shows of a part of a record. */
	private static final Set<String> SHOWN = Set.of("Signature", "RuntimeVisibleAnnotations", "RuntimeVisibleTypeAnnotations");

	private final byte[] code;
	private final ClassReader reader;
	private final char[] buffer;
	private int at;

	private Records(byte[] code) {
		this.code = code;
		reader = new ClassReader(code);
		buffer = new char[reader.getMaxStringLength()];
	}

	/** @return the same code, in which every part of the record says what it really has */
	static byte[] countAgain(byte[] code) {
		new Records(code).run();
		return code;
	}

	private void run() {
		at = reader.header + 6;
		for (int interfaces = number(); interfaces > 0; interfaces--) at += 2;
		for (int i = 0; i < 2; i++) skipMembers();
		for (int left = number(); left > 0; left--) {
			boolean isRecord = name().equals("Record");
			int start = at + 6;
			skipAttribute();
			if (isRecord) countParts(start, at);
		}
	}

	private void countParts(int start, int end) {
		at = start;
		for (int left = number(); left > 0; left--) {
			at += 4;
			int place = at;
			int count = number();
			int shown = 0;
			for (; shown < count && at < end && SHOWN.contains(name()); shown++) skipAttribute();
			code[place] = 0;
			code[place + 1] = (byte) shown; // one of each at most
		}
	}

	/** Fields or methods. */
	private void skipMembers() {
		for (int left = number(); left > 0; left--) {
			at += 6;
			for (int attributes = number(); attributes > 0; attributes--) skipAttribute();
		}
	}

	private void skipAttribute() {
		at += 6 + reader.readInt(at + 2);
	}

	private String name() {
		return reader.readUTF8(at, buffer);
	}

	private int number() {
		at += 2;
		return reader.readUnsignedShort(at - 2);
	}
}
