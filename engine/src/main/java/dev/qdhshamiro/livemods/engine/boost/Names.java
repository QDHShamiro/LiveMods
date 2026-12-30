package dev.qdhshamiro.livemods.engine.boost;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Names that Mixin, MixinExtras and {@link #free} invent. They end with a number that is another one each time. */
final class Names {
	private static final Pattern MIXIN = Pattern.compile("^((?:md|fd)[0-9a-f]{6}\\$.+?)\\$[0-9a-f]+(?=$|\\$mixinextras\\$)");
	private static final Pattern MIXIN_AT_THE_END = Pattern.compile("(_\\$md\\$[0-9a-f]{6})\\$[0-9a-f]+(?=$|\\$mixinextras\\$)");
	private static final Pattern MIDDLE = Pattern.compile("^(?:md|fd)[0-9a-f]{6}\\$(.+)\\$[0-9a-f]+$|^(.+)_\\$md\\$[0-9a-f]{6}\\$[0-9a-f]+$");
	private static final Pattern EXTRAS = Pattern.compile("(\\$mixinextras\\$(?:wrapped|bridge))\\$\\d+");
	private static final String BRIDGE = "mixinextras$bridge$";
	private static final Pattern HANDLER = Pattern.compile("^[a-zA-Z]+\\$[0-9a-z]+\\$(.+)$");
	private static final Pattern NUMBER = Pattern.compile("\\$\\d+$");
	private static final Pattern FREE = Pattern.compile("\\$livemods\\$\\d+$");

	private Names() {
	}

	/** @return the name without the changing numbers */
	static String plain(String name) {
		if (isFree(name)) return plain(FREE.matcher(name).replaceFirst(""));
		if (name.startsWith(BRIDGE)) return BRIDGE + plain(NUMBER.matcher(name.substring(BRIDGE.length())).replaceFirst(""));
		if (name.indexOf('$') < 0) return name;
		String plain = EXTRAS.matcher(name).replaceAll("$1");
		plain = MIXIN.matcher(plain).replaceFirst("$1");
		return MIXIN_AT_THE_END.matcher(plain).replaceFirst("$1");
	}

	/**
	 * @param taken the names and descs that are there, gets the new one
	 * @return a name for a member of a mod whose own one belongs to another mod
	 */
	static String free(String name, String desc, Set<String> taken) {
		int number = 0;
		while (!taken.add(name + "$livemods$" + number + desc)) number++;
		return name + "$livemods$" + number;
	}

	/** Whether the name is from {@link #free}. */
	static boolean isFree(String name) {
		return FREE.matcher(name).find();
	}

	static boolean isInvented(String name) {
		return !plain(name).equals(name);
	}

	/** Whether the name is from Mixin itself. */
	static boolean isMixin(String name) {
		return isInvented(name) && !name.contains("mixinextras$");
	}

	/**
	 * @param name  one of Mixin itself. It has the id of the mod inside, before or after the old name
	 * @param names what the mixin calls its members
	 * @return which of them it was
	 */
	static String original(String name, List<String> names) {
		Matcher parts = MIDDLE.matcher(name);
		if (!parts.matches()) return plain(name);
		String front = parts.group(1);
		String back = parts.group(2);
		return names.stream()
				.filter(each -> front != null ? endsWith(front, each) : (back + '$').startsWith(each + '$'))
				.max(Comparator.comparingInt(String::length)).orElse(plain(name));
	}

	/**
	 * @param name  of a method that Mixin calls for an injector. It has the kind of injector and the id of the mod in front
	 * @param names what the mixin calls its methods
	 * @return which of them it was, null if none
	 */
	static String hook(String name, List<String> names) {
		Matcher parts = HANDLER.matcher(name);
		return parts.matches() ? names.stream().filter(each -> endsWith(parts.group(1), each)).max(Comparator.comparingInt(String::length)).orElse(null) : null;
	}

	private static boolean endsWith(String name, String old) {
		return ('$' + name).endsWith('$' + old) || same(name, old);
	}

	/** If the old name started with the id of the mod, it is not there twice. */
	private static boolean same(String a, String b) {
		return a.replace('_', '$').equals(b.replace('_', '$'));
	}

	/** @param names the new name by the old name and desc */
	static void change(ClassNode node, Map<String, String> names) {
		if (names.isEmpty()) return;
		for (FieldNode field : node.fields) field.name = names.getOrDefault(field.name + field.desc, field.name);
		for (MethodNode method : node.methods) {
			method.name = names.getOrDefault(method.name + method.desc, method.name);
			change(method.instructions, node.name, names);
		}
	}

	static void change(InsnList code, String owner, Map<String, String> names) {
		if (names.isEmpty()) return;
		for (AbstractInsnNode insn : code) {
			if (insn instanceof MethodInsnNode call && call.owner.equals(owner)) {
				call.name = names.getOrDefault(call.name + call.desc, call.name);
			} else if (insn instanceof FieldInsnNode field && field.owner.equals(owner)) {
				field.name = names.getOrDefault(field.name + field.desc, field.name);
			} else if (insn instanceof InvokeDynamicInsnNode dynamic) {
				for (int i = 0; i < dynamic.bsmArgs.length; i++) dynamic.bsmArgs[i] = change(dynamic.bsmArgs[i], owner, names);
			} else if (insn instanceof LdcInsnNode constant) {
				constant.cst = change(constant.cst, owner, names);
			}
		}
	}

	private static Object change(Object value, String owner, Map<String, String> names) {
		if (!(value instanceof Handle handle) || !handle.getOwner().equals(owner)) return value;
		String name = names.get(handle.getName() + handle.getDesc());
		return name == null ? value : new Handle(handle.getTag(), owner, name, handle.getDesc(), handle.isInterface());
	}

	/** Mods open members up, and then the same call is written in another way. */
	static int sameCall(int opcode) {
		return opcode == Opcodes.INVOKESPECIAL ? Opcodes.INVOKEVIRTUAL : opcode;
	}
}
