package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.gate.GateExtension;
import dev.qdhshamiro.livemods.engine.gate.Gates;

/**
 * What new mods do while one class starts, although that is long over. Their steps run alone, as soon as they join. If
 * they change a statement of the game, that one runs once more and all code gets its new result.
 */
final class MissedStart {
	static final String METHOD = "<clinit>";
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String STEP = "livemods$start$";
	private static final Handle AGAIN = CodeChanger.link("again", String.class);
	/** Gives each value of a creature a number when the game starts. All later numbers would move. */
	private static final Set<String> COUNTERS = Set.of("net/minecraft/class_2945", "net/minecraft/network/syncher/SynchedEntityData");

	/** By mod the names of the hooks that only work from the next start of the game on. */
	private static final Map<String, Set<String>> SKIPPED = new TreeMap<>();
	private static final List<Step> LATER = new ArrayList<>();
	/** Classes that the game starts when all mods are ready. */
	static final Set<String> LAST = new HashSet<>();

	/** One hook of a new mod, with the name it has there. */
	record Hook(String mod, String name) {
		int gate() {
			return Gates.gateOf(mod);
		}
	}

	private static final class Step {
		final MethodNode code;
		final boolean isNew;
		final String type;
		final Set<Hook> hooks = new LinkedHashSet<>();
		/** Whether it makes new constants of an enum, and the list of all of them once more. */
		boolean isExtension;
		boolean isSkipped;
		boolean isLater;
		boolean isLast;
		MethodHandle handle;

		Step(Statements.Part part, String type, int number) {
			code = part.code();
			code.name = STEP + number;
			code.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC;
			isNew = part.isNew();
			this.type = type;
		}

		/** Whether it gives a value to a field that a mod brings. Some ask the mod for that, which only knows it after its start. */
		boolean fillsField() {
			return isNew && hooks.isEmpty();
		}

		boolean areOn(BitSet gates) {
			return hooks.stream().allMatch(hook -> gates.get(hook.gate()));
		}

		void skip() {
			for (Hook hook : hooks) skipped(type, hook);
		}

		@Override
		public String toString() {
			return hooks.isEmpty() ? type : String.join(", ", hooks.stream().map(hook -> type + '.' + hook.name).toList());
		}
	}

	private final Shape shape;
	private final String owner;
	private final List<Step> steps = new ArrayList<>();
	/** Hooks whose place was not found, because other mods have changed it. */
	private final Set<Hook> lost = new LinkedHashSet<>();
	private Map<String, Hook> hooks = Map.of();
	private boolean isDone;

	/** @param known what the start of the class did before the new mods */
	MissedStart(Shape shape, MethodNode start, List<AbstractInsnNode> known) throws NotLiveException {
		this.shape = shape;
		owner = shape.loaded.name;
		try {
			for (Statements.Part part : Statements.changed(owner, start, known)) steps.add(new Step(part, CodeChanger.shortName(owner), steps.size()));
		} catch (AnalyzerException | RuntimeException e) {
			throw new NotLiveException("It changes how " + CodeChanger.shortName(owner) + " starts in a way that needs a restart", e);
		}
	}

	List<InsnList> code() {
		return steps.stream().map(step -> step.code.instructions).toList();
	}

	/**
	 * Finds out what each step does and what has to stay as it is.
	 *
	 * @param complete the class with all mods
	 * @param hooks    those of the new mods by name and desc
	 */
	void look(ClassNode complete, Map<String, Hook> hooks) throws NotLiveException {
		this.hooks = hooks;
		ClassNode game = null;
		Set<Hook> found = new LinkedHashSet<>();
		for (Step step : steps) {
			step.hooks.addAll(hooksIn(step.code));
			found.addAll(step.hooks);
			if (step.isNew) continue;
			if (game == null) game = Reshaper.read(shape.original, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			step.isSkipped = hasToStay(step.code, game);
			step.isExtension = addsConstants(step.code);
			if (step.isExtension && step.isSkipped) throw tooLateFor(owner);
		}
		MethodNode start = Members.method(complete, METHOD, "()V");
		if (start != null) lost.addAll(hooksIn(start));
		lost.removeAll(found);
	}

	private List<Hook> hooksIn(MethodNode code) {
		return Stream.of(code.instructions.toArray()).filter(insn -> insn instanceof MethodInsnNode call && call.owner.equals(owner))
				.map(insn -> hooks.get(((MethodInsnNode) insn).name + ((MethodInsnNode) insn).desc)).filter(hook -> hook != null).toList();
	}

	/** Whether the game goes on with what it got from this statement, so that a second one would only be in the way. */
	private boolean hasToStay(MethodNode code, ClassNode game) {
		if (!Finals.isReady()) return true;
		for (AbstractInsnNode insn : code.instructions) {
			if (insn instanceof MethodInsnNode call && COUNTERS.contains(call.owner)) return true;
			if (!isOwnWrite(insn)) continue;
			FieldInsnNode field = (FieldInsnNode) insn;
			// a class with constants of its own kind: the game compares with them
			if (field.desc.equals('L' + owner + ';') || isWrittenLater(field, game)) return true;
		}
		return false;
	}

	/** A mod can make its constant on its own and put it into the list of all in another statement. All of it belongs together. */
	private boolean hasNewConstants() {
		if ((shape.loaded.access & Opcodes.ACC_ENUM) == 0) return false;
		return steps.stream().filter(step -> !step.isSkipped).flatMap(step -> Stream.of(step.code.instructions.toArray())).anyMatch(insn -> insn instanceof FieldInsnNode field
				&& field.getOpcode() == Opcodes.PUTSTATIC && field.owner.equals(owner) && field.desc.equals('L' + owner + ';') && Members.field(shape.loaded, field.name, field.desc) == null);
	}

	/** @throws NotLiveException if another new mod has done so before. Its constants would be made once more */
	private boolean addsConstants(MethodNode code) throws NotLiveException {
		if ((shape.loaded.access & Opcodes.ACC_ENUM) == 0) return false;
		boolean adds = false;
		for (AbstractInsnNode insn : code.instructions) {
			if (!(insn instanceof FieldInsnNode field) || field.getOpcode() != Opcodes.PUTSTATIC || !field.owner.equals(owner) || !field.desc.equals('L' + owner + ';')) continue;
			if (Members.field(shape.loaded, field.name, field.desc) != null) continue;
			if (shape.slotsWith(field.name, field.desc) != null) throw tooLateFor(owner);
			adds = true;
		}
		return adds;
	}

	/** @param type an enum */
	static NotLiveException tooLateFor(String type) {
		return new NotLiveException("It adds a value to " + CodeChanger.shortName(type) + ", which only works at the start");
	}

	private boolean isOwnWrite(AbstractInsnNode insn) {
		return insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTSTATIC && field.owner.equals(owner) && Members.field(shape.loaded, field.name, field.desc) != null;
	}

	private boolean isWrittenLater(FieldInsnNode wanted, ClassNode game) {
		for (MethodNode method : game.methods) {
			if (method.name.equals(METHOD)) continue;
			for (AbstractInsnNode insn : method.instructions) {
				if (isOwnWrite(insn) && ((FieldInsnNode) insn).name.equals(wanted.name) && ((FieldInsnNode) insn).desc.equals(wanted.desc)) return true;
			}
		}
		return false;
	}

	/** The mods are still off when the steps run, so their hooks must not ask. If others need them, too, the steps get a copy. */
	void open(ClassNode complete) {
		if ((shape.loaded.access & Opcodes.ACC_ENUM) != 0) copyLists(complete);
		for (MethodNode method : List.copyOf(complete.methods)) {
			if (!hooks.containsKey(method.name + method.desc) || steps.stream().noneMatch(step -> uses(step.code, method))) continue;
			MethodNode hook = method;
			if (complete.methods.stream().anyMatch(other -> !other.name.equals(METHOD) && uses(other, method))) {
				hook = new MethodNode(method.access, STEP + method.name, method.desc, null, null);
				method.accept(hook);
				complete.methods.add(hook);
				shape.add(hook.name, hook.desc, hook.access);
				for (Step step : steps) Names.change(step.code.instructions, owner, Map.of(method.name + method.desc, hook.name));
			}
			GateExtension.open(hook);
		}
	}

	/** The hidden method that lists all constants only gets its new code after the steps have run, so they take a copy of that. */
	private void copyLists(ClassNode complete) {
		for (MethodNode method : List.copyOf(complete.methods)) {
			if (!method.desc.equals("()[L" + owner + ';') || method.name.equals("values") || Members.method(shape.loaded, method.name, method.desc) == null) continue;
			if (steps.stream().noneMatch(step -> uses(step.code, method))) continue;
			MethodNode copy = new MethodNode(method.access, STEP + method.name, method.desc, null, null);
			method.accept(copy);
			complete.methods.add(copy);
			shape.add(copy.name, copy.desc, copy.access);
			for (Step step : steps) Names.change(step.code.instructions, owner, Map.of(method.name + method.desc, copy.name));
		}
	}

	private boolean uses(MethodNode code, MethodNode wanted) {
		for (AbstractInsnNode insn : code.instructions) {
			if (insn instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(wanted.name) && call.desc.equals(wanted.desc)) return true;
			if (!(insn instanceof InvokeDynamicInsnNode dynamic)) continue;
			for (Object value : dynamic.bsmArgs) {
				if (value instanceof Handle handle && handle.getOwner().equals(owner) && handle.getName().equals(wanted.name) && handle.getDesc().equals(wanted.desc)) return true;
			}
		}
		return false;
	}

	/** @return a method without arguments for each step */
	List<MethodNode> methods() {
		List<MethodNode> methods = new ArrayList<>();
		for (Step step : steps) {
			if (step.isSkipped) continue;
			if (!step.isNew) {
				for (AbstractInsnNode insn : step.code.instructions.toArray()) {
					if (!isOwnWrite(insn)) continue;
					FieldInsnNode field = (FieldInsnNode) insn;
					step.code.instructions.set(insn, new InvokeDynamicInsnNode(field.name, Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(field.desc)), AGAIN, owner));
				}
			}
			methods.add(step.code);
		}
		return methods;
	}

	/** Makes the new constants of an enum. The steps of other classes can ask for them by name. */
	void extend() throws Throwable {
		if (!hasNewConstants()) return;
		// without the new list, nobody finds them
		for (Step step : steps) step.isExtension |= !step.isNew && !step.isSkipped && step.hooks.isEmpty();
		runAll();
		isDone = true;
		Finals.forgetConstants(shape.type);
	}

	/** Runs the steps in the order of the class, if that has not happened yet. */
	void run() throws Throwable {
		if (!isDone) runAll();
	}

	private void runAll() throws Throwable {
		for (Step step : steps) {
			if (step.isSkipped) continue;
			step.handle = shape.code.findStatic(shape.code.lookupClass(), step.code.name, MethodType.methodType(void.class));
			step.isLast = LAST.contains(owner) && !step.hooks.isEmpty();
			if (step.isLast) {
				step.isLater = true;
				continue;
			}
			try {
				step.handle.invokeExact();
			} catch (Throwable e) {
				if (step.isExtension) throw e;
				step.isLast = step.fillsField();
				LOG.debug("{} waits until the mod is on", step, e);
				step.isLater = true;
			}
		}
	}

	/** The mods have joined. */
	void finish() {
		for (Hook hook : lost) skipped(CodeChanger.shortName(owner), hook);
		for (Step step : steps) {
			if (step.isLater) LATER.add(step);
			else if (step.isSkipped) step.skip();
		}
	}

	/** Runs the steps that had to wait until these mods have started. Those that fail get another chance, too. */
	static void runLast(Set<String> mods) {
		for (Step step : List.copyOf(LATER)) {
			if (!step.isLast || !step.hooks.stream().allMatch(hook -> mods.contains(hook.mod))) continue;
			try {
				step.handle.invokeExact();
				LATER.remove(step);
			} catch (Throwable e) {
				LOG.debug("{} waits until the mod is on", step, e);
			}
		}
	}

	/** Gives the steps that failed another chance now that these mods are on. */
	static void runLater(BitSet gates) {
		for (Step step : List.copyOf(LATER)) {
			if (!step.areOn(gates)) continue;
			LATER.remove(step);
			try {
				step.handle.invokeExact();
			} catch (Throwable e) {
				LOG.warn("{} does not work in a running game", step, e);
				step.skip();
			}
		}
	}

	/** Remembers a hook that came too late. */
	static void skipped(String type, Hook hook) {
		LOG.info("{}.{} of {} only works from the next start of the game on", type, hook.name, hook.mod);
		synchronized (SKIPPED) {
			SKIPPED.computeIfAbsent(hook.mod, key -> new TreeSet<>()).add(type + '.' + hook.name);
		}
	}

	/** @return what only works from the next start of the game on */
	static List<String> skipped(String mod) {
		synchronized (SKIPPED) {
			return List.copyOf(SKIPPED.getOrDefault(mod, Set.of()));
		}
	}
}
