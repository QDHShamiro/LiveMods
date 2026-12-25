package dev.qdhshamiro.livemods.engine.boost;

import java.util.HashSet;
import java.util.Set;

import org.objectweb.asm.ClassReader;

/**
 * What the code of a class can reach, without reading the code.
 *
 * @param types   internal names
 * @param members name and desc of methods and fields, of any class
 */
record Mentions(Set<String> types, Set<String> members) {
	private static final int CLASS = 7;
	private static final int NAME_AND_TYPE = 12;

	static Mentions in(ClassReader reader) {
		Mentions mentions = new Mentions(new HashSet<>(), new HashSet<>());
		char[] buffer = new char[reader.getMaxStringLength()];
		for (int i = 1; i < reader.getItemCount(); i++) {
			int offset = reader.getItem(i);
			if (offset == 0) continue;
			int tag = reader.readByte(offset - 1);
			if (tag == CLASS) mentions.types.add(reader.readUTF8(offset, buffer));
			else if (tag == NAME_AND_TYPE) mentions.members.add(reader.readUTF8(offset, buffer) + reader.readUTF8(offset + 2, buffer));
		}
		return mentions;
	}
}
