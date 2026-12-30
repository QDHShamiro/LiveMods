package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.injection.throwables.InjectionError;
import org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.transformers.MixinClassWriter;
import org.spongepowered.asm.util.asm.MarkerNode;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

import dev.qdhshamiro.livemods.engine.gate.GateExtension;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;

/**
 * Puts the mixins of new mods into one loaded class. First Mixin does its normal work on a copy. Then the result is
 * split: new code for the methods Java knows, and a hidden class for all methods that were not there before.
 */
final class Reshaper {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	static final String HIDDEN = "$livemods";
	private static final String CALLBACK = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
	private static final Handle FORWARD = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(Links.class), "forward",
			MethodType.methodType(CallSite.class, Lookup.class, String.class, MethodType.class, String.class, String.class).toMethodDescriptorString(), false);
	private static final Handle CREATED = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(Links.class), "created",
			MethodType.methodType(CallSite.class, Lookup.class, String.class, MethodType.class, String.class, String.class).toMethodDescriptorString(), false);
	/**
	 * What Java writes for everything. An own version of a class may only be faster or read better, so where the game asks
	 * for it by the name of the class, it gets that one, and Java itself goes on with its own.
	 */
	private static final Set<String> SHORTCUTS = Set.of("toString()Ljava/lang/String;", "removeIf(Ljava/util/function/Predicate;)Z",
			"forEach(Ljava/util/function/Consumer;)V", "spliterator()Ljava/util/Spliterator;", "stream()Ljava/util/stream/Stream;",
			"parallelStream()Ljava/util/stream/Stream;", "toArray()[Ljava/lang/Object;", "toArray([Ljava/lang/Object;)[Ljava/lang/Object;");
	private static final int NOT_FORWARDED = Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE;
	private static final int ADDED = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC;

	final Shape shape;
	private final Members members;
	private final SortedSet<IMixinInfo> mixins;
	private final Predicate<String> isNew;
	/** By mixin the hooks that have missed how the objects of this class came up, see {@link LateObjects}. */
	private final Map<String, List<String>> tooLate = new HashMap<>();
	/** What those hooks are called in the class. */
	private final List<Missed> missed = new ArrayList<>();
	/** Those that change how an object comes up which is there already. */
	private final List<MissedStart.Hook> skipped = new ArrayList<>();
	/** By mixin the hooks that fill fields of the mod whenever the game creates an object of this class. */
	private final Map<String, List<String>> filling = new HashMap<>();
	/** The ones of them that every object would have gone through. */
	private final List<Missed> filled = new ArrayList<>();
	/** By mixin the hooks in the constructors that old objects have missed for good. */
	private final Map<String, List<String>> lost = new HashMap<>();
	/** By mixin the hooks that could run now if a world has opened without them, see {@link MissedOpening}. */
	private final Map<String, List<String>> opening = new HashMap<>();
	private final Map<String, Missed> opened = new HashMap<>();
	private MissedOpening.Order openingOrder;
	/** For the class that starts the game, see {@link MissedMain}. */
	private final Map<MethodNode, MissedStart.Hook> first = new LinkedHashMap<>();
	/** By mixin the hooks in what the game runs once at its start, see {@link MissedBoot}. */
	private final Map<String, List<String>> boot = new HashMap<>();
	private final Map<String, Missed> booted = new HashMap<>();
	private Map<String, Integer> bootOrder = Map.of();
	/** What the new mods do when the class starts, null if there is nothing to do. */
	private MissedStart start;
	/** What prepares the added fields of an object, null if there is nothing to do. */
	private MethodNode fields;
	/** The code of {@link #fields}. */
	private final InsnList preparation = new InsnList();
	private Slots slots;
	private byte[] newCode;
	/** See {@link #asLoaded()}. */
	private ClassNode asLoaded;

	/** @param turn see {@link LateObjects.Missed} */
	private record Missed(String name, String desc, String mod, int turn) {
		Missed at(int turn) {
			return new Missed(name, desc, mod, turn);
		}
	}

	/** @param isNew whether a class belongs to the new mods */
	Reshaper(Shape shape, Members members, SortedSet<IMixinInfo> mixins, Predicate<String> isNew) {
		this.isNew = isNew;
		this.shape = shape;
		this.members = members;
		this.mixins = mixins;
	}

	static ClassNode read(byte[] code, int flags) {
		return read(new ClassReader(code), flags);
	}

	static ClassNode read(ClassReader reader, int flags) {
		ClassNode node = new ClassNode();
		reader.accept(node, flags);
		return node;
	}

	/** The math library of the game is older than what the links need. */
	static byte[] write(ClassNode node) {
		if ((node.version & 0xFFFF) < Opcodes.V1_8) node.version = Opcodes.V1_8;
		ClassWriter writer = new MixinClassWriter(ClassWriter.COMPUTE_FRAMES);
		node.accept(writer);
		return writer.toByteArray();
	}

	/**
	 * Step 1: finds out what the class would look like and what is new.
	 *
	 * @param leaves whether a mod without a switch goes out of the class
	 */
	void merge(LateMixins mixin, boolean leaves) throws NotLiveException {
		ClassNode file = members.raw(shape.loaded.name);
		members.know(shape.loaded);
		if (mixins.isEmpty() && !leaves) { // only here because of what a child gets
			accept(mixin, read(shape.complete, ClassReader.EXPAND_FRAMES));
			return;
		}
		for (IMixinInfo each : mixins) check(each);
		Map<String, List<Hook>> untouched = HookRegistry.all();
		ClassNode node = read(shape.complete, ClassReader.EXPAND_FRAMES);
		if (file != null) sort(node, file);
		// on top of the old copy, mixins would find places taken, so only the whole class new will do
		boolean replaces = mixin.hasRetired(node);
		if (replaces) mixin.removeRetired(node);
		SortedSet<IMixinInfo> all = mixin.mixinsFor(shape.type.getName());
		Rebuild rebuild = replaces || all.size() > mixins.size() ? new Rebuild(shape, mixin, all, mixins) : null;
		NotLiveException problem = null;
		if (!mixins.isEmpty()) {
			try {
				problem = layer(mixin, node);
			} catch (NotLiveException e) {
				if (rebuild == null) throw e;
				// what the others have made of the class is in the way, so it only shows on a clean one what to prepare
				problem = e;
				node = rebuild.before();
				layer(mixin, node);
			}
		}
		if (rebuild != null) {
			Map<String, List<Hook>> layered = HookRegistry.all();
			Map<ClassInfo.Method, String> accessors = mixin.accessors(all);
			try {
				node = rebuild(rebuild, node, untouched);
			} catch (NotLiveException e) {
				mixin.restore(accessors);
				if (replaces) throw e;
				if (problem != null) {
					problem.addSuppressed(e);
					throw problem;
				}
				HookRegistry.reset(layered);
				LOG.info("The new mixins for {} go on top of the others: {}", name(), e.getMessage());
			}
		} else if (problem != null) {
			throw problem;
		}
		Set<String> joining = mixins.stream().map(IMixinInfo::getClassName).collect(Collectors.toSet());
		if (fields != null) shape.prepared.add(new Rebuild.Prepared(joining, Rebuild.Step.of(preparation, node.name, Map.of())));
		shape.late.addAll(joining);
		accept(mixin, node);
	}

	/** Java tells the methods in an order of its own. But a mixin that says nothing but a name means the first one in the file. */
	private static void sort(ClassNode node, ClassNode file) {
		Map<String, Integer> places = new HashMap<>();
		for (MethodNode method : file.methods) places.put(method.name + method.desc, places.size());
		node.methods.sort(Comparator.comparingInt(method -> places.getOrDefault(method.name + method.desc, places.size())));
	}

	private ClassNode rebuild(Rebuild rebuild, ClassNode layered, Map<String, List<Hook>> untouched) throws NotLiveException {
		HookRegistry.reset(untouched);
		rebuild.check();
		HookRegistry.reset(untouched);
		HookRegistry.forget(shape.type.getName());
		List<InsnList> code = new ArrayList<>();
		if (start != null) code.addAll(start.code());
		if (fields != null) code.add(fields.instructions);
		return rebuild.run(layered, code, preparation);
	}

	/**
	 * Puts only the new mixins on top of the class. That is enough if no other mod changes it, and it shows what the new
	 * mods want to prepare.
	 *
	 * @return why they do not fit there, or null
	 */
	private NotLiveException layer(LateMixins mixin, ClassNode node) throws NotLiveException {
		MethodNode old = Members.method(node, MissedStart.METHOD, "()V");
		List<AbstractInsnNode> known = old == null ? List.of() : List.of(old.instructions.toArray());
		boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
		MethodNode probe = probe(node);
		if (!isInterface) node.methods.add(probe);
		NotLiveException problem = null;
		try {
			mixin.apply(node, mixins);
		} catch (NotLiveException e) {
			// hooks have their turn at the very end, when everything to prepare is there already
			if (!(e.getCause() instanceof InjectionError || e.getCause() instanceof InvalidInjectionException)) throw e;
			problem = e;
		}
		node.methods.remove(probe);

		List<AbstractInsnNode> prepares = preparation(probe);
		for (AbstractInsnNode insn : prepares) {
			if (insn instanceof TypeInsnNode type && type.desc.startsWith(CALLBACK)) throw new NotLiveException("It changes how " + name() + " is created in a way that needs a restart");
		}
		for (MethodNode method : node.methods) {
			if (method.name.equals("<init>")) removePreparation(method, prepares);
			if (method.name.equals(MissedStart.METHOD)) start = new MissedStart(shape, method, known);
		}
		if (!prepares.isEmpty()) {
			for (AbstractInsnNode insn : prepares) {
				probe.instructions.remove(insn);
				preparation.add(insn);
			}
			preparation.add(new InsnNode(Opcodes.RETURN));
			fields = asStatic(Shape.FIELDS, "(L" + node.name + ";)V", preparation, probe);
		}
		return problem;
	}

	/** Finds out what is new in the finished class. */
	private void accept(LateMixins mixin, ClassNode node) throws NotLiveException {
		List<FieldNode> added = new ArrayList<>();
		if (!tooLate.isEmpty()) findMissed(node);
		if (!opening.isEmpty()) {
			find(node, opening, opened);
			openingOrder = MissedOpening.order(shape.type, node, opened::containsKey);
		}
		if (!boot.isEmpty()) {
			find(node, boot, booted);
			bootOrder = MissedBoot.order(node, booted::containsKey);
			// they run before their mod is on, and the game never calls them
			for (MethodNode method : node.methods) {
				if (bootOrder.containsKey(method.name + method.desc)) GateExtension.open(method);
			}
		}
		if (start != null) start.look(node, hooks(node));
		if (MissedMain.isStartOfGame(shape.loaded.name)) openFirst(node);
		for (FieldNode field : node.fields) {
			if (Members.field(shape.loaded, field.name, field.desc) == null && shape.slotsWith(field.name, field.desc) == null) added.add(field);
		}
		if (!added.isEmpty()) {
			List<Set<String>> constructors = findFilled(node);
			Map<String, Lacking.Needs> lacking = findLacking(node, constructors, added);
			shape.lacking.putAll(lacking);
			shape.slots.add(slots = new Slots(added, !filled.isEmpty() || !lacking.isEmpty()));
		}
		if (name().equals("Level")) {
			System.out.println("DIAG level filling=" + filling + " tooLate=" + tooLate + " lost=" + lost + " missed=" + missed + " filled=" + filled + " added=" + added.stream().map(field -> field.name).toList());
			for (MethodNode method : node.methods) {
				if (method.name.contains("initLithiumData")) System.out.println("DIAG hook " + method.name + method.desc + " kept=" + kept(method.desc) + " annotations=" + (method.visibleAnnotations == null ? null : method.visibleAnnotations.stream().map(each -> each.desc).toList()));
				if (!method.name.equals("<init>")) continue;
				System.out.println("DIAG constructor " + method.desc);
				for (AbstractInsnNode insn : method.instructions) if (insn instanceof MethodInsnNode call) System.out.println("DIAG   calls " + call.owner + '.' + call.name + call.desc);
			}
			for (IMixinInfo each : mixins) for (MethodNode method : each.getClassNode(ClassReader.SKIP_DEBUG).methods) {
				if (!mentions(method, "<init>")) continue;
				System.out.println("DIAG mixin " + each.getClassName() + '.' + method.name + method.desc + " canWait=" + LateObjects.canWait(method, kept(method.desc)) + " parameters=" + (method.invisibleParameterAnnotations == null ? null : java.util.Arrays.stream(method.invisibleParameterAnnotations).map(list -> list == null ? "null" : list.stream().map(one -> one.desc + one.values).toList().toString()).toList()));
			}
		}
		for (String type : node.interfaces) addInterface(type);
		for (MethodNode method : node.methods) {
			if (method.name.equals(MissedStart.METHOD)) continue;
			MethodNode old = Members.method(shape.loaded, method.name, method.desc);
			if (old != null && ((old.access ^ method.access) & Opcodes.ACC_STATIC) == 0) continue;
			if (old != null) throw new NotLiveException("It turns " + method.name + " of " + name() + " into something else");
			checkAdded(method);
			shape.add(method.name, method.desc, method.access);
		}
		for (MethodNode method : shape.loaded.methods) {
			// invented methods only have callers that are gone, too, or still running
			if (!method.name.equals("<clinit>") && !Names.isInvented(method.name) && !mixin.isRetired(Rebuild.mixinOf(method.visibleAnnotations))
					&& Members.method(node, method.name, method.desc) == null) throw new NotLiveException("It removes " + method.name + " from " + name());
		}
		shape.complete = write(node);
	}

	/** The mods are still off when these run, and main never will again. */
	private void openFirst(ClassNode node) {
		Map<String, MissedStart.Hook> hooks = hooks(node);
		for (MethodNode hook : MissedMain.atHead(node, hooks::containsKey)) {
			GateExtension.open(hook);
			first.put(hook, hooks.get(hook.name + hook.desc));
		}
	}

	private String name() {
		return CodeChanger.shortName(shape.loaded.name);
	}

	/** Mixin puts what prepares added fields into every constructor. In this one there is nothing else. */
	private static MethodNode probe(ClassNode node) {
		MethodNode probe = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, "<init>", '(' + Type.getDescriptor(Shape.class) + ")V", null, null);
		probe.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
		probe.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName == null ? "java/lang/Object" : node.superName, "<init>", "()V", false));
		probe.instructions.add(new InsnNode(Opcodes.RETURN));
		probe.maxStack = 1;
		probe.maxLocals = 2;
		return probe;
	}

	private static List<AbstractInsnNode> preparation(MethodNode probe) {
		AbstractInsnNode tail = tail(probe);
		List<AbstractInsnNode> code = new ArrayList<>();
		for (AbstractInsnNode insn = tail == null ? null : tail.getPrevious(); insn != null; insn = insn.getPrevious()) {
			if (insn instanceof MethodInsnNode call && call.name.equals("<init>") && call.desc.equals("()V") && insn.getPrevious() == probe.instructions.getFirst()) return code;
			code.add(0, insn);
		}
		return List.of();
	}

	private static AbstractInsnNode tail(MethodNode constructor) {
		for (AbstractInsnNode insn : constructor.instructions) {
			if (insn instanceof MarkerNode marker && marker.type == MarkerNode.INITIALISER_TAIL) return insn;
		}
		return null;
	}

	/** Fields are prepared when somebody looks at them, for old and new objects alike. */
	private void removePreparation(MethodNode constructor, List<AbstractInsnNode> code) throws NotLiveException {
		AbstractInsnNode tail = code.isEmpty() ? null : tail(constructor);
		if (tail == null) return;
		for (int i = code.size() - 1; i >= 0; i--) {
			AbstractInsnNode insn = tail.getPrevious();
			if (insn == null || insn.getOpcode() != code.get(i).getOpcode()) throw new NotLiveException("It changes how " + name() + " is created in a way that needs a restart");
			constructor.instructions.remove(insn);
		}
	}

	private static MethodNode asStatic(String name, String desc, InsnList code, MethodNode from) {
		MethodNode method = new MethodNode(ADDED, name, desc, null, null);
		method.instructions = code;
		method.tryCatchBlocks = from.tryCatchBlocks;
		method.maxLocals = from.maxLocals;
		method.maxStack = from.maxStack;
		return method;
	}

	private void check(IMixinInfo mixin) throws NotLiveException {
		ClassNode node = mixin.getClassNode(ClassReader.SKIP_DEBUG);
		for (MethodNode method : node.methods) {
			if (MissedOpening.canRun(shape.type, method)) note(opening, mixin, method);
			if (MissedBoot.canRun(shape.type, method)) note(boot, mixin, method);
			String once = LateObjects.calledOnce(shape.type);
			if (once != null && mentions(method, once)) {
				if (LateObjects.canWaitForCall(method, once)) note(tooLate, mixin, method);
				else skipped.add(new MissedStart.Hook(modOf(mixin), method.name));
			}
			if (!mentions(method, "<init>") || LateObjects.isOver(node, method)) continue;
			if (LateObjects.isThereForGood(shape.type)) {
				if (LateObjects.canWait(method, kept(method.desc))) {
					note(tooLate, mixin, method);
				} else {
					skipped.add(new MissedStart.Hook(modOf(mixin), method.name));
					note(lost, mixin, method);
				}
			} else if (LateObjects.fills(node, method, kept(method.desc), members, isNew)) {
				note(filling, mixin, method);
			} else if (LateObjects.comesAndGoes(shape.type) && LateObjects.canComeLate(node, method, kept(method.desc), members, isNew)) {
				note(tooLate, mixin, method);
			} else {
				note(lost, mixin, method);
			}
		}
	}

	/** @return for each argument of a hook in a constructor the field that still has it, or null */
	private List<KeptField> kept(String hook) {
		return KeptField.of(asLoaded(), hook);
	}

	/** The class with the code that has made the old objects. */
	private ClassNode asLoaded() {
		if (asLoaded == null) asLoaded = read(shape.original, ClassReader.SKIP_DEBUG);
		return asLoaded;
	}

	private static void note(Map<String, List<String>> hooks, IMixinInfo mixin, MethodNode hook) {
		hooks.computeIfAbsent(mixin.getClassName(), key -> new ArrayList<>()).add(hook.name);
	}

	/** By name and desc the hooks of the new mods. */
	private Map<String, MissedStart.Hook> hooks(ClassNode node) {
		Map<String, MissedStart.Hook> hooks = new HashMap<>();
		for (IMixinInfo mixin : mixins) {
			List<String> names = mixin.getClassNode(ClassReader.SKIP_CODE).methods.stream().map(method -> method.name).toList();
			for (MethodNode method : node.methods) {
				String hook = mixin.getClassName().equals(Rebuild.mixinOf(method.visibleAnnotations)) ? Names.hook(method.name, names) : null;
				if (hook != null) hooks.put(method.name + method.desc, new MissedStart.Hook(modOf(mixin), hook));
			}
		}
		return hooks;
	}

	private static String modOf(IMixinInfo mixin) {
		return mixin.getConfig().getDecoration(FabricUtil.KEY_MOD_ID);
	}

	/** The constructors call the hooks in the right order, and none that did not find its place. */
	private void findMissed(ClassNode node) {
		Map<String, Missed> hooks = new HashMap<>();
		List<MissedStart.Hook> lost = find(node, tooLate, hooks);
		if (LateObjects.isThereForGood(shape.type)) skipped.addAll(lost);
		for (MethodNode constructor : node.methods) {
			if (!LateObjects.isOnlyAtTheStart(shape.type, constructor)) continue;
			LateObjects.Turns turns = new LateObjects.Turns(shape.type, constructor);
			for (AbstractInsnNode insn : constructor.instructions) {
				turns.pass(insn);
				called(node, insn, name -> {
					Missed hook = hooks.remove(name);
					if (hook != null) missed.add(hook.at(turns.now()));
				});
			}
		}
	}

	/** @param found gets name and desc. Of several hooks around the same call, each one is handed to the one further out */
	private static void called(ClassNode node, AbstractInsnNode insn, Consumer<String> found) {
		if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) found.accept(call.name + call.desc);
		if (!(insn instanceof InvokeDynamicInsnNode dynamic)) return;
		for (Object value : dynamic.bsmArgs) {
			if (!(value instanceof Handle handle) || !handle.getOwner().equals(node.name) || !handle.getName().startsWith("mixinextras$bridge$")) continue;
			for (AbstractInsnNode inner : Members.method(node, handle.getName(), handle.getDesc()).instructions) called(node, inner, found);
		}
	}

	/**
	 * Nobody knows which constructor has made an old object. So only what all of them do is sure.
	 *
	 * @return for each of them the hooks that fill fields
	 */
	private List<Set<String>> findFilled(ClassNode node) {
		Map<String, Missed> hooks = new HashMap<>();
		find(node, filling, hooks);
		List<Set<String>> constructors = new ArrayList<>();
		for (MethodNode constructor : node.methods) {
			if (!constructor.name.equals("<init>") || startOfParent(constructor) == null) continue;
			constructors.add(hooksIn(node, constructor, hooks));
		}
		if (constructors.isEmpty()) return constructors;
		Set<String> all = new LinkedHashSet<>(constructors.get(0));
		constructors.forEach(all::retainAll);
		all.forEach(name -> filled.add(hooks.get(name)));
		return constructors;
	}

	private Map<String, Lacking.Needs> findLacking(ClassNode node, List<Set<String>> constructors, List<FieldNode> added) {
		Map<String, Missed> hooks = new HashMap<>();
		find(node, lost, hooks);
		Set<String> sure = filled.stream().map(each -> each.name + each.desc).collect(Collectors.toSet());
		Set<String> fields = added.stream().filter(field -> (field.access & Opcodes.ACC_STATIC) == 0).map(field -> field.name + field.desc).collect(Collectors.toSet());
		return new Lacking(node, fields).find(hooks.keySet(), sure, constructors);
	}

	/** @return name and desc of those that the constructor calls */
	private static Set<String> hooksIn(ClassNode node, MethodNode constructor, Map<String, Missed> hooks) {
		Set<String> found = new LinkedHashSet<>();
		for (AbstractInsnNode insn : constructor.instructions) {
			if (insn instanceof MethodInsnNode call && call.owner.equals(node.name) && hooks.containsKey(call.name + call.desc)) found.add(call.name + call.desc);
		}
		return found;
	}

	/** @return the {@code super(...)} of the constructor, null if it calls another one of the class */
	private AbstractInsnNode startOfParent(MethodNode constructor) {
		for (AbstractInsnNode insn : constructor.instructions) {
			if (insn instanceof MethodInsnNode call && call.name.equals("<init>") && CodeChanger.isStartOfParent(constructor, call)) return call.owner.equals(shape.loaded.name) ? null : call;
		}
		return null;
	}

	/**
	 * @param wanted by mixin what the hooks are called in it
	 * @param hooks  gets what they are called in the class, by name and desc
	 * @return those that are not there
	 */
	private List<MissedStart.Hook> find(ClassNode node, Map<String, List<String>> wanted, Map<String, Missed> hooks) {
		List<MissedStart.Hook> lost = new ArrayList<>();
		for (IMixinInfo mixin : mixins) {
			List<String> mine = wanted.get(mixin.getClassName());
			if (mine == null) continue;
			List<String> names = mixin.getClassNode(ClassReader.SKIP_CODE).methods.stream().map(method -> method.name).toList();
			Set<String> found = new HashSet<>();
			for (MethodNode method : node.methods) {
				String hook = mixin.getClassName().equals(Rebuild.mixinOf(method.visibleAnnotations)) ? Names.hook(method.name, names) : null;
				if (!mine.contains(hook)) continue;
				found.add(hook);
				hooks.put(method.name + method.desc, new Missed(method.name, method.desc, modOf(mixin), 0));
			}
			for (String name : mine) {
				if (!found.contains(name)) lost.add(new MissedStart.Hook(modOf(mixin), name));
			}
		}
		return lost;
	}

	private static boolean mentions(MethodNode hook, String method) {
		return mentions(hook.visibleAnnotations, method) || mentions(hook.invisibleAnnotations, method);
	}

	private static boolean mentions(Object value, String method) {
		if (value instanceof String text) return text.startsWith(method);
		if (value instanceof AnnotationNode annotation) return mentions(annotation.values, method);
		return value instanceof List<?> list && list.stream().anyMatch(each -> mentions(each, method));
	}

	private void addInterface(String type) throws NotLiveException {
		if (shape.interfaces.contains(type) || members.isImplemented(shape.loaded.name, type)) return;
		// code of Java itself cannot learn to look for it, with this one it only has to copy
		if ((type.startsWith("java/") || type.startsWith("javax/")) && !type.equals(Copies.CLONEABLE)) {
			throw new NotLiveException("It makes " + name() + " a " + CodeChanger.shortName(type) + ", which Java only allows at the start");
		}
		shape.interfaces.add(type);
		ClassNode node = members.raw(type);
		if (node == null) throw new NotLiveException(CodeChanger.shortName(type) + " is missing");
		for (MethodNode method : node.methods) shape.duckMethods.add(method.name + method.desc);
		for (String parent : node.interfaces) addInterface(parent);
	}

	/** The game never calls an added method by itself. If it should replace one of a parent, that one has to help. */
	private void checkAdded(MethodNode method) throws NotLiveException {
		if ((method.access & Opcodes.ACC_NATIVE) != 0) {
			throw new NotLiveException("It adds " + method.name + " to " + name() + " in a way that needs a restart");
		}
		if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) return;
		Members.Found inherited = members.find(shape.loaded.name, method.name, method.desc);
		if (inherited == null || inherited.has(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) return;
		// Java promises nothing about when or whether it calls this one, and nobody else may call a clone
		if (method.name.equals("finalize") && method.desc.equals("()V") || method.name.equals("clone") && method.desc.startsWith("()")) return;
		// every child that Java makes objects of has to have its own anyway
		if (inherited.has(Opcodes.ACC_ABSTRACT) && (shape.loaded.access & Opcodes.ACC_ABSTRACT) != 0) return;
		ClassNode parent = inherited.owner();
		if (parent.name.startsWith("java/") && SHORTCUTS.contains(method.name + method.desc)) return;
		boolean isInterface = (parent.access & Opcodes.ACC_INTERFACE) != 0;
		if (parent.name.startsWith("java/") || inherited.has(NOT_FORWARDED) || !inherited.has(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)
				|| isInterface && !isOnlyIn(parent.name, shape.loaded.name, method.name, method.desc)) throw tooLateFor(method.name);
		shape.overrides.put(method.name + method.desc, parent.name);
	}

	private NotLiveException tooLateFor(String method) {
		return new NotLiveException("It gives " + name() + " its own " + method + ", which Java only allows at the start");
	}

	/** Whether no other interface of the class has something to say about the method. */
	private boolean isOnlyIn(String parent, String type, String name, String desc) {
		return members.interfacesWith(type, name, desc).stream().allMatch(each -> members.isImplemented(parent, each));
	}

	/**
	 * Makes sure that Java gets to a method through the parent that has it, and only for the right objects.
	 *
	 * @param changed internal names of the classes whose code gets links
	 */
	void checkOverrides(Set<String> changed) throws NotLiveException {
		for (var each : shape.overrides.entrySet()) {
			int split = each.getKey().indexOf('(');
			String name = each.getKey().substring(0, split);
			String desc = each.getKey().substring(split);
			String parent = each.getValue();
			for (String type = members.parent(shape.loaded.name); type != null && !type.equals(parent) && !type.startsWith("java/"); type = members.parent(type)) {
				if (!changed.contains(type) && callsParent(type, name, desc)) throw tooLateFor(name);
			}
			if ((members.raw(parent).access & Opcodes.ACC_INTERFACE) == 0) continue;
			for (Class<?> child : Boost.childrenOf(shape.type)) {
				String type = child.getName().replace('.', '/');
				Members.Found found = members.find(type, name, desc);
				if (found != null && (found.owner().access & Opcodes.ACC_INTERFACE) != 0 && !isOnlyIn(parent, type, name, desc)) throw tooLateFor(name);
			}
		}
	}

	private static boolean callsParent(String type, String name, String desc) throws NotLiveException {
		for (MethodNode method : read(Members.code(type), ClassReader.SKIP_DEBUG).methods) {
			for (AbstractInsnNode insn : method.instructions) {
				if (insn.getOpcode() == Opcodes.INVOKESPECIAL && insn instanceof MethodInsnNode call && call.name.equals(name) && call.desc.equals(desc)) return true;
			}
		}
		return false;
	}

	/** Step 2: writes the code, now that all classes are known. */
	void write(World world) throws NotLiveException {
		String home = shape.loaded.name + HIDDEN;
		CodeChanger inPlace = new CodeChanger(world, members, shape.loaded, CodeChanger.Place.LOADED, shape.loaded.name);
		CodeChanger moved = new CodeChanger(world, members, shape.loaded, CodeChanger.Place.MOVED, home);
		ClassNode complete = read(shape.complete, ClassReader.SKIP_FRAMES);
		ClassNode result = read(shape.original, ClassReader.SKIP_FRAMES);
		ClassNode hidden = new ClassNode();
		hidden.visit(Math.max(result.version, Opcodes.V17), Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, home, null, "java/lang/Object", null);
		hidden.sourceFile = result.sourceFile;

		// the interface cannot get them any more, so they are next to it
		if (world.isDuck(shape.loaded.name) && (result.access & Opcodes.ACC_INTERFACE) != 0) {
			for (MethodNode copy : LateClasses.defaults(complete)) {
				shape.add(copy.name, copy.desc, copy.access);
				hidden.methods.add(copy);
			}
		}
		if (start != null) start.open(complete);
		for (MethodNode method : complete.methods) {
			if (method.name.equals(MissedStart.METHOD)) continue;
			Lacking.Needs needs = shape.lacking.get(method.name + method.desc);
			if (needs != null) needs.close(method, shape.loaded.name);
			Shape.Added added = shape.added(method.name, method.desc);
			if (added == null) {
				Shape.Added own = shape.forwards.get(method.name + method.desc);
				if (own != null) forward(method, own, hidden);
				if (method.name.equals("<init>")) markNew(method);
				inPlace.change(method);
				replace(Members.method(result, method.name, method.desc), method);
			} else {
				if ((method.access & Opcodes.ACC_ABSTRACT) != 0) addNoCode(method);
				if ((method.access & Opcodes.ACC_SYNCHRONIZED) != 0) MethodLock.add(method, (method.access & Opcodes.ACC_STATIC) != 0, shape.loaded.name);
				method.access = ADDED;
				method.desc = added.movedDesc();
				method.signature = null;
				method.visibleAnnotations = method.invisibleAnnotations = null;
				method.visibleParameterAnnotations = method.invisibleParameterAnnotations = null;
				method.visibleAnnotableParameterCount = method.invisibleAnnotableParameterCount = 0;
				hidden.methods.add(method);
			}
		}
		for (MethodNode bridge : inPlace.bridges()) {
			shape.add(bridge.name, bridge.desc, bridge.access);
			hidden.methods.add(bridge);
		}
		if (start != null) hidden.methods.addAll(start.methods());
		if (fields != null) hidden.methods.add(fields);
		for (MethodNode method : hidden.methods) moved.change(method);
		hidden.methods.addAll(moved.bridges());
		try {
			newCode = write(result);
			shape.hidden = write(hidden);
		} catch (RuntimeException | LinkageError e) {
			throw new NotLiveException("Its code for " + name() + " needs a restart", e);
		}
	}

	/** For an added method that only a child has code for. */
	private static void addNoCode(MethodNode method) {
		String error = Type.getInternalName(AbstractMethodError.class);
		method.instructions.add(new TypeInsnNode(Opcodes.NEW, error));
		method.instructions.add(new InsnNode(Opcodes.DUP));
		method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, error, "<init>", "()V", false));
		method.instructions.add(new InsnNode(Opcodes.ATHROW));
		method.maxLocals = (Type.getArgumentsAndReturnSizes(method.desc) >> 2);
		method.maxStack = 2;
	}

	/** Everything that has not been here is older than the mods, and {@link Slots} finishes it. */
	private void markNew(MethodNode constructor) {
		AbstractInsnNode start = startOfParent(constructor);
		if (start == null) return;
		for (Slots each : shape.slots) {
			if (!each.knowsNew) continue;
			InsnList code = new InsnList();
			code.add(new VarInsnNode(Opcodes.ALOAD, 0));
			code.add(new InvokeDynamicInsnNode("created", "(L" + shape.loaded.name + ";)V", CREATED, shape.loaded.name, each.names().get(0)));
			constructor.instructions.insert(start, code);
		}
	}

	/** The code goes next to the class. What stays only decides which code to run. */
	private void forward(MethodNode method, Shape.Added own, ClassNode hidden) {
		MethodNode moved = asStatic(own.name(), own.movedDesc(), method.instructions, method);
		moved.localVariables = method.localVariables;
		// super.name() comes here directly, past the lock of the method itself
		if ((method.access & Opcodes.ACC_SYNCHRONIZED) != 0) MethodLock.add(moved, (method.access & Opcodes.ACC_STATIC) != 0, shape.loaded.name);
		hidden.methods.add(moved);
		InsnList code = new InsnList();
		int slot = 0;
		for (Type argument : Type.getArgumentTypes(own.movedDesc())) {
			code.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
			slot += argument.getSize();
		}
		code.add(new InvokeDynamicInsnNode(method.name, own.movedDesc(), FORWARD, shape.loaded.name, method.desc));
		code.add(new InsnNode(Type.getReturnType(method.desc).getOpcode(Opcodes.IRETURN)));
		method.instructions = code;
		method.tryCatchBlocks = new ArrayList<>();
		method.localVariables = null;
		method.maxLocals = slot;
		method.maxStack = slot + 2;
	}

	private static void replace(MethodNode old, MethodNode next) {
		old.instructions = next.instructions;
		old.tryCatchBlocks = next.tryCatchBlocks;
		old.localVariables = next.localVariables;
		old.visibleLocalVariableAnnotations = old.invisibleLocalVariableAnnotations = null;
		old.maxLocals = next.maxLocals;
		old.maxStack = next.maxStack;
	}

	byte[] newCode() {
		return newCode;
	}

	/** Step 3: Java checks the hidden class. Nothing uses it yet. */
	void define() throws NotLiveException {
		try {
			if (fields != null) shape.prepares = slots;
			shape.define();
			if (!filled.isEmpty()) slots.missed(hooks(filled));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			throw new NotLiveException("Its code for " + name() + " needs a restart", e);
		}
	}

	/** Step 4: does what the new mods have missed when the class has started. */
	void start() throws Throwable {
		if (start != null) start.run();
	}

	/** Step 5: nothing can go wrong any more. */
	void finish() {
		for (MissedStart.Hook hook : skipped) MissedStart.skipped(name(), hook);
		if (start != null) start.finish();
	}

	/** @return what has to run on the objects that are there, once the mods are on */
	List<LateObjects.Missed> missed() throws ReflectiveOperationException {
		return hooks(missed);
	}

	/** @return what has to run once the mods are on, if a world is open then */
	List<MissedOpening.Hook> opening() throws ReflectiveOperationException {
		List<MissedOpening.Hook> hooks = new ArrayList<>();
		if (openingOrder == null) return hooks;
		for (String each : openingOrder.early()) hooks.add(opening(opened.get(each), true));
		for (String each : openingOrder.late()) hooks.add(opening(opened.get(each), false));
		return hooks;
	}

	/** @return what has to run before the new mods start, because main has run without them */
	List<MissedMain.Hook> first() throws ReflectiveOperationException {
		List<MissedMain.Hook> hooks = new ArrayList<>();
		for (var each : first.entrySet()) {
			MethodNode code = each.getKey();
			hooks.add(new MissedMain.Hook(each.getValue(), name(), shape.find(shape.added(code.name, code.desc))));
		}
		return hooks;
	}

	/** @return what has to run before the mods start */
	List<MissedBoot.Hook> boot() throws ReflectiveOperationException {
		List<MissedBoot.Hook> hooks = new ArrayList<>();
		for (Map.Entry<String, Integer> each : bootOrder.entrySet()) {
			Missed hook = booted.get(each.getKey());
			hooks.add(new MissedBoot.Hook(new MissedStart.Hook(hook.mod, hook.name), name(), shape.find(shape.added(hook.name, hook.desc)), each.getValue()));
		}
		return hooks;
	}

	private MissedOpening.Hook opening(Missed hook, boolean isEarly) throws ReflectiveOperationException {
		return new MissedOpening.Hook(new MissedStart.Hook(hook.mod, hook.name), shape.type, shape.find(shape.added(hook.name, hook.desc)), isEarly);
	}

	private List<LateObjects.Missed> hooks(List<Missed> names) throws ReflectiveOperationException {
		List<LateObjects.Missed> hooks = new ArrayList<>();
		for (Missed each : names) {
			List<Field> kept = new ArrayList<>();
			for (KeptField field : kept(each.desc)) kept.add(field == null ? null : field.open(shape.type));
			hooks.add(new LateObjects.Missed(Gates.gateOf(each.mod), shape.type, each.turn, name() + '.' + each.name, shape.find(shape.added(each.name, each.desc)), kept));
		}
		return hooks;
	}

	/** @return the classes with their new code */
	static Map<Class<?>, byte[]> results(List<Reshaper> all) {
		return all.stream().collect(Collectors.toMap(each -> each.shape.type, Reshaper::newCode));
	}
}
