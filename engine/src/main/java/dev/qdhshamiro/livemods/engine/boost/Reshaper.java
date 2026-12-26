package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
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
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.transformers.MixinClassWriter;
import org.spongepowered.asm.util.asm.MarkerNode;

import dev.qdhshamiro.livemods.engine.gate.GateExtension;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.gate.Hook;
import dev.qdhshamiro.livemods.engine.gate.HookRegistry;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * Puts the mixins of new mods into one loaded class. First Mixin does its normal work on a copy. Then the result is
 * split: new code for the methods Java knows, and a hidden class for all methods that were not there before.
 */
final class Reshaper {
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final String HIDDEN = "$livemods";
	private static final String START = "livemods$start";
	private static final String CALLBACK = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
	private static final String FIELDS = "livemods$fields";
	private static final Handle FORWARD = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(Links.class), "forward",
			MethodType.methodType(CallSite.class, Lookup.class, String.class, MethodType.class, String.class, String.class).toMethodDescriptorString(), false);
	private static final Handle CREATED = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(Links.class), "created",
			MethodType.methodType(CallSite.class, Lookup.class, String.class, MethodType.class, String.class, String.class).toMethodDescriptorString(), false);
	private static final int NOT_FORWARDED = Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_SYNCHRONIZED;
	private static final int ADDED = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC;

	final Shape shape;
	private final Members members;
	private final SortedSet<IMixinInfo> mixins;
	private final Predicate<String> isNew;
	/** Whether a mod adds something at the end of the start of the class, see {@link LateStart}. */
	private boolean startsLate;
	/** By mixin the hooks that have missed how the objects of this class came up, see {@link LateObjects}. */
	private final Map<String, List<String>> tooLate = new HashMap<>();
	/** What those hooks are called in the class. */
	private final List<Missed> missed = new ArrayList<>();
	/** By mixin the hooks that fill fields of the mod whenever the game creates an object of this class. */
	private final Map<String, List<String>> filling = new HashMap<>();
	/** The ones of them that every object would have gone through. */
	private final List<Missed> filled = new ArrayList<>();
	/** What prepares the added static fields, null if there is nothing to do. */
	private MethodNode start;
	/** What prepares the added fields of an object, null if there is nothing to do. */
	private MethodNode fields;
	/** The code of {@link #fields}. */
	private final InsnList preparation = new InsnList();
	private Slots slots;
	private byte[] newCode;
	private byte[] hiddenCode;

	private record Missed(String name, String desc, String mod) {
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

	/** Step 1: finds out what the class would look like and what is new. */
	void merge(LateMixins mixin) throws NotLiveException {
		ClassNode file = members.raw(shape.loaded.name);
		members.know(shape.loaded);
		if (mixins.isEmpty()) { // only here because of what a child gets
			accept(read(shape.complete, ClassReader.EXPAND_FRAMES));
			return;
		}
		for (IMixinInfo each : mixins) check(each);
		Map<String, List<Hook>> untouched = HookRegistry.all();
		ClassNode node = read(shape.complete, ClassReader.EXPAND_FRAMES);
		if (file != null) sort(node, file);
		NotLiveException problem = layer(mixin, node);
		SortedSet<IMixinInfo> all = mixin.mixinsFor(shape.type.getName());
		if (all.size() > mixins.size()) {
			Map<String, List<Hook>> layered = HookRegistry.all();
			try {
				node = rebuild(new Rebuild(shape, mixin, all, mixins), node, untouched);
			} catch (NotLiveException e) {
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
		if (fields != null) shape.prepared.addAll(Rebuild.Step.of(preparation, node.name, Map.of()));
		for (IMixinInfo each : mixins) shape.late.add(each.getClassName());
		accept(node);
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
		List<InsnList> code = Stream.of(start, fields).filter(Objects::nonNull).map(method -> method.instructions).toList();
		return rebuild.run(layered, code, preparation);
	}

	/**
	 * Puts only the new mixins on top of the class. That is enough if no other mod changes it, and it shows what the new
	 * mods want to prepare.
	 *
	 * @return why they do not fit there, or null
	 */
	private NotLiveException layer(LateMixins mixin, ClassNode node) throws NotLiveException {
		node.methods.removeIf(method -> method.name.equals("<clinit>"));
		boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
		MethodNode probe = probe(node);
		if (!isInterface) node.methods.add(probe);
		if (startsLate) node.methods.add(emptyStart());
		NotLiveException problem = null;
		try {
			mixin.apply(node, mixins);
		} catch (NotLiveException e) {
			// this one comes at the very end, when everything to prepare is there already
			if (!(e.getCause() instanceof InjectionError)) throw e;
			problem = e;
		}
		node.methods.remove(probe);

		List<AbstractInsnNode> prepares = preparation(probe);
		for (AbstractInsnNode insn : prepares) {
			if (insn instanceof TypeInsnNode type && type.desc.startsWith(CALLBACK)) throw new NotLiveException("It changes how " + name() + " is created in a way that needs a restart");
		}
		for (MethodNode method : node.methods) {
			if (method.name.equals("<init>")) removePreparation(method, prepares);
			if (method.name.equals("<clinit>")) start = asStatic(START, "()V", method.instructions, method);
		}
		if (!prepares.isEmpty()) {
			for (AbstractInsnNode insn : prepares) {
				probe.instructions.remove(insn);
				preparation.add(insn);
			}
			preparation.add(new InsnNode(Opcodes.RETURN));
			fields = asStatic(FIELDS, "(L" + node.name + ";)V", preparation, probe);
		}
		node.methods.removeIf(method -> method.name.equals("<clinit>"));
		return problem;
	}

	/** Finds out what is new in the finished class. */
	private void accept(ClassNode node) throws NotLiveException {
		List<FieldNode> added = new ArrayList<>();
		if (!tooLate.isEmpty()) findMissed(node);
		for (FieldNode field : node.fields) {
			if (Members.field(shape.loaded, field.name, field.desc) == null && shape.slotsWith(field.name, field.desc) == null) added.add(field);
		}
		if (!added.isEmpty()) {
			findFilled(node);
			shape.slots.add(slots = new Slots(added, !filled.isEmpty()));
		}
		for (String type : node.interfaces) addInterface(type);
		for (MethodNode method : node.methods) {
			MethodNode old = Members.method(shape.loaded, method.name, method.desc);
			if (old != null && ((old.access ^ method.access) & Opcodes.ACC_STATIC) == 0) continue;
			if (old != null) throw new NotLiveException("It turns " + method.name + " of " + name() + " into something else");
			checkAdded(method);
			shape.add(method.name, method.desc, method.access);
		}
		for (MethodNode method : shape.loaded.methods) {
			// invented methods only have callers that are gone, too, or still running
			if (!method.name.equals("<clinit>") && !Names.isInvented(method.name) && Members.method(node, method.name, method.desc) == null) throw new NotLiveException("It removes " + method.name + " from " + name());
		}
		shape.complete = write(node);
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

	/** What the game does at the start of the class is over. Here is only room for what the new mods add. */
	private static MethodNode emptyStart() {
		MethodNode start = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
		start.instructions.add(new InsnNode(Opcodes.RETURN));
		return start;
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
			if (LateStart.canRun(shape.loaded.name, method)) {
				startsLate = true;
			} else if (LateObjects.isThereForGood(shape.type) && mentions(method, "<init>") && LateObjects.canWait(shape.loaded.name, node, method, isNew)) {
				if (!LateObjects.isOver(node, method)) tooLate.computeIfAbsent(mixin.getClassName(), key -> new ArrayList<>()).add(method.name);
			} else if (mentions(method, "<clinit>") || LateObjects.isThereForGood(shape.type) && mentions(method, "<init>")) {
				throw tooLate();
			} else if (LateObjects.fills(shape.loaded.name, node, method, isNew)) {
				filling.computeIfAbsent(mixin.getClassName(), key -> new ArrayList<>()).add(method.name);
			} else if (LateObjects.comesAndGoes(shape.type) && mentions(method, "<init>") && LateObjects.canWait(shape.loaded.name, node, method, isNew)) {
				tooLate.computeIfAbsent(mixin.getClassName(), key -> new ArrayList<>()).add(method.name);
			}
		}
		for (var inner : node.innerClasses) {
			if (!inner.name.startsWith(node.name + '$') || !uses(inner.name, node.name)) continue;
			throw new NotLiveException("Its code for " + name() + " has classes inside that need a restart");
		}
	}

	/** The constructors call the hooks in the right order, and none that did not find its place. */
	private void findMissed(ClassNode node) throws NotLiveException {
		Map<String, Missed> hooks = new HashMap<>();
		if (!find(node, tooLate, hooks) && LateObjects.isThereForGood(shape.type)) throw tooLate();
		for (MethodNode constructor : node.methods) {
			if (constructor.name.equals("<init>")) hooksIn(node, constructor, hooks).forEach(name -> missed.add(hooks.remove(name)));
		}
	}

	/** Nobody knows which constructor has made an old object. So only what all of them do is sure. */
	private void findFilled(ClassNode node) {
		Map<String, Missed> hooks = new HashMap<>();
		find(node, filling, hooks);
		Set<String> all = null;
		for (MethodNode constructor : node.methods) {
			if (!constructor.name.equals("<init>") || startOfParent(constructor) == null) continue;
			Set<String> here = hooksIn(node, constructor, hooks);
			if (all == null) all = here;
			else all.retainAll(here);
		}
		if (all != null) all.forEach(name -> filled.add(hooks.get(name)));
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
	 * @return whether all of them are there
	 */
	private boolean find(ClassNode node, Map<String, List<String>> wanted, Map<String, Missed> hooks) {
		boolean all = true;
		for (IMixinInfo mixin : mixins) {
			List<String> mine = wanted.get(mixin.getClassName());
			if (mine == null) continue;
			List<String> names = mixin.getClassNode(ClassReader.SKIP_CODE).methods.stream().map(method -> method.name).toList();
			Set<String> found = new HashSet<>();
			for (MethodNode method : node.methods) {
				String hook = mixin.getClassName().equals(Rebuild.mixinOf(method.visibleAnnotations)) ? Names.hook(method.name, names) : null;
				if (!mine.contains(hook)) continue;
				found.add(hook);
				hooks.put(method.name + method.desc, new Missed(method.name, method.desc, mixin.getConfig().getDecoration(FabricUtil.KEY_MOD_ID)));
			}
			all &= found.containsAll(mine);
		}
		return all;
	}

	private NotLiveException tooLate() {
		return new NotLiveException("It changes how " + name() + " starts, and that has already happened");
	}

	private static boolean mentions(MethodNode hook, String method) {
		return mentions(hook.visibleAnnotations, method) || mentions(hook.invisibleAnnotations, method);
	}

	private static boolean mentions(Object value, String method) {
		if (value instanceof String text) return text.startsWith(method);
		if (value instanceof AnnotationNode annotation) return mentions(annotation.values, method);
		return value instanceof List<?> list && list.stream().anyMatch(each -> mentions(each, method));
	}

	private static boolean uses(String type, String owner) throws NotLiveException {
		for (MethodNode method : read(Members.code(type), ClassReader.SKIP_DEBUG).methods) {
			for (AbstractInsnNode insn : method.instructions) {
				if (insn instanceof MethodInsnNode call && call.owner.equals(owner) || insn instanceof FieldInsnNode field && field.owner.equals(owner)) return true;
			}
		}
		return false;
	}

	private void addInterface(String type) throws NotLiveException {
		if (shape.interfaces.contains(type) || members.isImplemented(shape.loaded.name, type)) return;
		if (!World.current().isDuck(type) && !isNew.test(type)) {
			throw new NotLiveException("It makes " + name() + " a " + CodeChanger.shortName(type) + ", which Java only allows at the start");
		}
		shape.interfaces.add(type);
		ClassNode node = members.raw(type);
		if (node == null) throw new NotLiveException(CodeChanger.shortName(type) + " is missing");
		for (String parent : node.interfaces) addInterface(parent);
	}

	/** The game never calls an added method by itself. If it should replace one of a parent, that one has to help. */
	private void checkAdded(MethodNode method) throws NotLiveException {
		if ((method.access & (Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
			throw new NotLiveException("It adds " + method.name + " to " + name() + " in a way that needs a restart");
		}
		if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) return;
		Members.Found inherited = members.find(shape.loaded.name, method.name, method.desc);
		if (inherited == null || inherited.has(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) return;
		ClassNode parent = inherited.owner();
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

		for (MethodNode method : complete.methods) {
			Shape.Added added = shape.added(method.name, method.desc);
			if (added == null) {
				Shape.Added own = shape.forwards.get(method.name + method.desc);
				if (own != null) forward(method, own, hidden);
				if (method.name.equals("<init>")) markNew(method);
				inPlace.change(method);
				replace(Members.method(result, method.name, method.desc), method);
			} else {
				method.access = ADDED;
				method.desc = added.movedDesc();
				method.signature = null;
				method.visibleAnnotations = method.invisibleAnnotations = null;
				method.visibleParameterAnnotations = method.invisibleParameterAnnotations = null;
				method.visibleAnnotableParameterCount = method.invisibleAnnotableParameterCount = 0;
				if (startsLate && isCalledAtStart(method.name)) GateExtension.open(method);
				hidden.methods.add(method);
			}
		}
		for (MethodNode bridge : inPlace.bridges()) {
			shape.add(bridge.name, bridge.desc, bridge.access);
			hidden.methods.add(bridge);
		}
		if (start != null) hidden.methods.add(start);
		if (fields != null) hidden.methods.add(fields);
		for (MethodNode method : hidden.methods) moved.change(method);
		hidden.methods.addAll(moved.bridges());
		try {
			newCode = write(result);
			hiddenCode = write(hidden);
		} catch (RuntimeException | LinkageError e) {
			throw new NotLiveException("Its code for " + name() + " needs a restart", e);
		}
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

	/** The mods are still off then, but this is the only time that it runs. */
	private boolean isCalledAtStart(String method) {
		for (AbstractInsnNode insn : start.instructions) {
			if (insn instanceof MethodInsnNode call && call.owner.equals(shape.loaded.name) && call.name.equals(method)) return true;
		}
		return false;
	}

	/** The code goes next to the class. What stays only decides which code to run. */
	private void forward(MethodNode method, Shape.Added own, ClassNode hidden) {
		MethodNode moved = asStatic(own.name(), own.movedDesc(), method.instructions, method);
		moved.localVariables = method.localVariables;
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
			Lookup lookup = MethodHandles.privateLookupIn(shape.type, MethodHandles.lookup());
			shape.code = lookup.defineHiddenClass(hiddenCode, false, Lookup.ClassOption.NESTMATE);
			shape.code.ensureInitialized(shape.code.lookupClass());
			if (fields != null) slots.setup(shape.code.findStatic(shape.code.lookupClass(), FIELDS, MethodType.methodType(void.class, shape.type)));
			if (!filled.isEmpty()) slots.missed(hooks(filled));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			throw new NotLiveException("Its code for " + name() + " needs a restart", e);
		}
		String from = shape.type.getName();
		String to = shape.code.lookupClass().getName();
		for (Shape.Added added : shape.methods.values()) ModOwners.moved(from, added.name(), added.desc(), to, added.movedDesc());
	}

	/** Step 4: prepares the added static fields. */
	void start() throws Throwable {
		if (start != null) shape.code.findStatic(shape.code.lookupClass(), START, MethodType.methodType(void.class)).invoke();
	}

	/** @return what has to run on the objects that are there, once the mods are on */
	List<LateObjects.Missed> missed() throws ReflectiveOperationException {
		return hooks(missed);
	}

	private List<LateObjects.Missed> hooks(List<Missed> names) throws ReflectiveOperationException {
		List<LateObjects.Missed> hooks = new ArrayList<>();
		for (Missed each : names) {
			hooks.add(new LateObjects.Missed(Gates.gateOf(each.mod), shape.type, name() + '.' + each.name, shape.find(shape.added(each.name, each.desc))));
		}
		return hooks;
	}

	/** @return the classes with their new code */
	static Map<Class<?>, byte[]> results(List<Reshaper> all) {
		return all.stream().collect(Collectors.toMap(each -> each.shape.type, Reshaper::newCode));
	}
}
