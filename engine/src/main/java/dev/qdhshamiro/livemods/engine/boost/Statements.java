package dev.qdhshamiro.livemods.engine.boost;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * Cuts a method into statements to find those that mods have changed. If the method has run long ago, only these are
 * missing.
 */
final class Statements {
	/**
	 * @param code  a method of its own without arguments
	 * @param isNew whether it is only what the mods have added. Otherwise it is a whole statement of the game with their
	 *              changes, and the old version of it has run
	 */
	record Part(MethodNode code, boolean isNew) {
	}

	private final String owner;
	private final MethodNode method;
	private final List<AbstractInsnNode> all;
	private final Map<AbstractInsnNode, Integer> places = new IdentityHashMap<>();

	private Statements(String owner, MethodNode method) {
		this.owner = owner;
		this.method = method;
		all = List.of(method.instructions.toArray());
		for (int i = 0; i < all.size(); i++) places.put(all.get(i), i);
	}

	/**
	 * @param owner  internal name of the class
	 * @param method static and without arguments, with the changes of the mods
	 * @param known  the same instructions in the order from before the mods
	 */
	static List<Part> changed(String owner, MethodNode method, List<AbstractInsnNode> known) throws AnalyzerException {
		return new Statements(owner, method).changed(known);
	}

	private List<Part> changed(List<AbstractInsnNode> known) throws AnalyzerException {
		Set<AbstractInsnNode> old = Collections.newSetFromMap(new IdentityHashMap<>());
		old.addAll(known);
		if (all.stream().noneMatch(insn -> isReal(insn) && !old.contains(insn))) return List.of();
		BitSet gone = gone(known);
		List<Integer> borders = borders();
		List<Part> parts = new ArrayList<>();
		boolean isEnum = false; // one that has got new values above this place
		boolean hasMore = false; // a constant that its hidden method can put in the list
		for (int i = 1; i < borders.size(); i++) {
			int from = borders.get(i - 1);
			int to = borders.get(i);
			List<AbstractInsnNode> code = all.subList(from, to);
			List<AbstractInsnNode> added = code.stream().filter(insn -> !old.contains(insn)).toList();
			hasMore |= added.stream().anyMatch(this::isConstant);
			if (added.stream().noneMatch(Statements::isReal)) {
				boolean isList = hasMore && valuesIn(code) != null;
				isEnum |= isList;
				MethodNode again = isList || isEnum && keepsValues(code) ? copy(code) : null;
				if (again != null) parts.add(new Part(again, false));
				continue;
			}
			FieldInsnNode values = valuesIn(code);
			if (values != null && gone.get(from, to).isEmpty()) {
				isEnum = true;
				MethodNode more = more(values, added);
				if (more != null) {
					parts.add(new Part(more, false));
					continue;
				}
			}
			boolean isNew = code.stream().noneMatch(insn -> isReal(insn) && old.contains(insn));
			MethodNode alone = isNew ? copy(code) : null;
			if (alone == null && gone.get(from, to).isEmpty()) {
				alone = copy(added);
				if (alone != null && !works(alone)) alone = null;
			}
			MethodNode part = alone == null ? copy(code) : alone;
			if (part == null) throw new AnalyzerException(added.get(0), "its parts do not fit together");
			parts.add(new Part(part, alone != null));
		}
		return parts;
	}

	private boolean isConstant(AbstractInsnNode insn) {
		return insn.getOpcode() == Opcodes.PUTSTATIC && insn instanceof FieldInsnNode field && field.owner.equals(owner) && field.desc.equals('L' + owner + ';');
	}

	/** @return the end of the statement if it fills the hidden list of all values of an enum, or null */
	private FieldInsnNode valuesIn(List<AbstractInsnNode> code) {
		return end(code) instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTSTATIC && field.owner.equals(owner)
				&& field.desc.equals("[L" + owner + ';') && code.stream().anyMatch(this::makesValues) ? field : null;
	}

	private static AbstractInsnNode end(List<AbstractInsnNode> code) {
		for (int i = code.size() - 1; i >= 0; i--) {
			if (isReal(code.get(i))) return code.get(i);
		}
		return null;
	}

	/** Java has a hidden method that puts the values in a list. */
	private boolean makesValues(AbstractInsnNode insn) {
		return insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals(owner) && call.desc.equals("()[L" + owner + ';') && !call.name.equals("values");
	}

	/** The values that are there stay the same objects, and only the new ones go behind them. */
	private MethodNode more(FieldInsnNode values, List<AbstractInsnNode> added) {
		List<AbstractInsnNode> code = new ArrayList<>(List.of(new FieldInsnNode(Opcodes.GETSTATIC, values.owner, values.name, values.desc)));
		code.addAll(added);
		code.add(values);
		MethodNode more = copy(code);
		return more != null && works(more) ? more : null;
	}

	/** Whether the enum keeps something else that it has made from all its values. */
	private boolean keepsValues(List<AbstractInsnNode> code) {
		if (!(end(code) instanceof FieldInsnNode field) || field.getOpcode() != Opcodes.PUTSTATIC || !field.owner.equals(owner) || field.desc.equals('L' + owner + ';')) return false;
		return code.stream().anyMatch(insn -> insn instanceof FieldInsnNode from && from.getOpcode() == Opcodes.GETSTATIC && from.owner.equals(owner) && from.desc.equals("[L" + owner + ';')
				|| insn instanceof MethodInsnNode call && isValues(call.owner, call.name, call.desc)
				|| insn instanceof InvokeDynamicInsnNode dynamic && Stream.of(dynamic.bsmArgs).anyMatch(value -> value instanceof Handle handle && isValues(handle.getOwner(), handle.getName(), handle.getDesc())));
	}

	private boolean isValues(String type, String name, String desc) {
		return type.equals(owner) && name.equals("values") && desc.equals("()[L" + owner + ';');
	}

	private static boolean isReal(AbstractInsnNode insn) {
		return insn.getOpcode() >= 0;
	}

	/** The places where something of the game is missing now, because a mod does it in another way. */
	private BitSet gone(List<AbstractInsnNode> known) {
		BitSet gone = new BitSet();
		int last = 0;
		for (AbstractInsnNode insn : known) {
			Integer place = places.get(insn);
			if (place != null) last = place;
			else if (isReal(insn)) gone.set(last);
		}
		return gone;
	}

	/** Between two statements nothing is on the stack, nobody jumps over that place and no variable is needed later. */
	private List<Integer> borders() throws AnalyzerException {
		Frame<BasicValue>[] frames = new Analyzer<>(new BasicInterpreter()).analyzeAndComputeMaxs(owner, method);
		int[] over = new int[all.size() + 2];
		for (int i = 0; i < all.size(); i++) {
			for (LabelNode target : targets(all.get(i))) connect(over, i, places.get(target));
		}
		for (TryCatchBlockNode block : method.tryCatchBlocks) {
			connect(over, places.get(block.start), places.get(block.end));
			connect(over, places.get(block.start), places.get(block.handler));
		}
		BitSet[] read = read();
		List<Integer> borders = new ArrayList<>(List.of(0));
		int open = 0;
		for (int i = 1; i < all.size(); i++) {
			open += over[i];
			if (open == 0 && frames[i] != null && frames[i].getStackSize() == 0 && read[i].isEmpty()) borders.add(i);
		}
		borders.add(all.size());
		return borders;
	}

	private static void connect(int[] over, int a, int b) {
		over[Math.min(a, b) + 1]++;
		over[Math.max(a, b) + 1]--;
	}

	/** By place the variables that somebody reads later without writing them first. */
	private BitSet[] read() {
		BitSet[] read = new BitSet[all.size() + 1];
		Arrays.setAll(read, i -> new BitSet());
		for (boolean isDone = false; !isDone;) {
			isDone = true;
			for (int i = all.size() - 1; i >= 0; i--) {
				AbstractInsnNode insn = all.get(i);
				BitSet now = new BitSet();
				if (goesOn(insn)) now.or(read[i + 1]);
				for (LabelNode target : targets(insn)) now.or(read[places.get(target)]);
				if (insn instanceof VarInsnNode local) now.set(local.var, local.getOpcode() <= Opcodes.SALOAD);
				if (insn instanceof IincInsnNode local) now.set(local.var);
				for (TryCatchBlockNode block : method.tryCatchBlocks) {
					if (places.get(block.start) <= i && i < places.get(block.end)) now.or(read[places.get(block.handler)]);
				}
				if (now.equals(read[i])) continue;
				read[i] = now;
				isDone = false;
			}
		}
		return read;
	}

	private static boolean goesOn(AbstractInsnNode insn) {
		int opcode = insn.getOpcode();
		return opcode != Opcodes.GOTO && opcode != Opcodes.ATHROW && opcode != Opcodes.TABLESWITCH && opcode != Opcodes.LOOKUPSWITCH && (opcode < Opcodes.IRETURN || opcode > Opcodes.RETURN);
	}

	private static List<LabelNode> targets(AbstractInsnNode insn) {
		if (insn instanceof JumpInsnNode jump) return List.of(jump.label);
		List<LabelNode> targets = new ArrayList<>();
		if (insn instanceof TableSwitchInsnNode table) {
			targets.addAll(table.labels);
			targets.add(table.dflt);
		} else if (insn instanceof LookupSwitchInsnNode lookup) {
			targets.addAll(lookup.labels);
			targets.add(lookup.dflt);
		}
		return targets;
	}

	/** @return null if this code jumps to somewhere else */
	private MethodNode copy(List<AbstractInsnNode> code) {
		MethodNode copy = new MethodNode(Opcodes.ACC_STATIC, method.name, "()V", null, null);
		Map<LabelNode, LabelNode> labels = new HashMap<>();
		for (AbstractInsnNode insn : code) {
			if (insn instanceof LabelNode label) labels.put(label, new LabelNode());
		}
		for (AbstractInsnNode insn : code) {
			if (!labels.keySet().containsAll(targets(insn))) return null;
			if (!(insn instanceof FrameNode) && !(insn instanceof LineNumberNode)) copy.instructions.add(insn.clone(labels));
		}
		for (TryCatchBlockNode block : method.tryCatchBlocks) {
			if (labels.containsKey(block.start) && labels.containsKey(block.end) && labels.containsKey(block.handler)) {
				copy.tryCatchBlocks.add(new TryCatchBlockNode(labels.get(block.start), labels.get(block.end), labels.get(block.handler), block.type));
			}
		}
		copy.instructions.add(new InsnNode(Opcodes.RETURN));
		copy.maxLocals = method.maxLocals;
		copy.maxStack = method.maxStack;
		return copy;
	}

	/** Whether the code gets by without what the game has prepared around it. */
	private boolean works(MethodNode code) {
		try {
			Frame<BasicValue>[] frames = new Analyzer<>(new BasicVerifier()).analyze(owner, code);
			Frame<BasicValue> end = frames[frames.length - 1];
			return end == null || end.getStackSize() == 0;
		} catch (AnalyzerException | RuntimeException e) {
			return false;
		}
	}
}
