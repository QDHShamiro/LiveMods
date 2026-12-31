package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Changes code so that it reaches what mods added to loaded classes. Java itself would not find those members, so every
 * place that uses one gets a link from {@link Links}. Everything else stays as it is.
 */
final class CodeChanger {
	/** Where the code will be. */
	enum Place {
		/** In a class that is not loaded yet. */
		NEW,
		/** In a loaded class that keeps its members. */
		LOADED,
		/** In the hidden class next to a loaded class. */
		MOVED
	}

	private static final String OBJECT = "java/lang/Object";
	private static final Set<String> HANDLES = Set.of("java/lang/invoke/MethodHandle", "java/lang/invoke/VarHandle");
	private static final String LAMBDAS = "java/lang/invoke/LambdaMetafactory";
	private static final String SWITCHES = "java/lang/runtime/SwitchBootstraps";
	private static final Handle METHOD = link("method", String.class, String.class, int.class);
	private static final Handle FIELD = link("field", String.class, String.class, int.class);
	private static final Handle MEMBER = link("member", String.class, String.class, int.class, String.class);
	private static final Handle REBIND = link("rebind", MethodHandle.class, String.class, Object[].class);
	private static final Handle LAMBDA = link("lambda", MethodHandle.class, Object[].class);
	private static final Handle DUCK = link("duck", String.class, String.class);
	private static final Handle IS_DUCK = link("isDuck", String.class);
	private static final Handle TYPE_SWITCH = link("typeSwitch", MethodHandle.class, String.class, Object[].class);
	private static final Handle BY_NAME = link("byName");

	private final World world;
	private final Members members;
	private final ClassNode user;
	private final Place place;
	/** The class the code will be in. */
	private final String home;
	/** A copy that Mixin has made uses private parts of its class. Java does not let it, unless the two started together. */
	private final boolean byMixin;
	private final List<MethodNode> bridges = new ArrayList<>();

	CodeChanger(World world, Members members, ClassNode user, Place place, String home) {
		this.world = world;
		this.members = members;
		this.user = user;
		this.place = place;
		this.home = home;
		byMixin = place == Place.NEW && LateClasses.copiedFor(user.name) != null;
	}

	static Handle link(String name, Class<?>... arguments) {
		Class<?>[] all = Stream.concat(Stream.of(MethodHandles.Lookup.class, String.class, MethodType.class), Stream.of(arguments)).toArray(Class<?>[]::new);
		return new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(Links.class), name, MethodType.methodType(CallSite.class, all).toMethodDescriptorString(), false);
	}

	/**
	 * Small static methods the changed code needs next to it. For {@link Place#LOADED} they belong into the hidden class
	 * and still have to be changed for that place.
	 */
	List<MethodNode> bridges() {
		return bridges;
	}

	/** @return whether anything had to be changed */
	boolean change(MethodNode method) throws NotLiveException {
		boolean changed = false;
		for (AbstractInsnNode insn : method.instructions.toArray()) {
			if (insn instanceof MethodInsnNode call) {
				changed |= changeCall(method, call);
			} else if (insn instanceof FieldInsnNode field) {
				changed |= changeField(method, field);
			} else if (insn instanceof TypeInsnNode type) {
				changed |= changeType(method, type);
			} else if (insn instanceof InvokeDynamicInsnNode dynamic) {
				changed |= changeDynamic(method, dynamic);
			}
		}
		return changed;
	}

	private boolean changeCall(MethodNode method, MethodInsnNode call) throws NotLiveException {
		if (call.owner.startsWith("[")) return false;
		if (HANDLES.contains(call.owner) && !call.name.equals("invokeExact") && isDuck(Type.getReturnType(call.desc))) {
			// a handle checks what it returns, like a cast
			call.desc = Type.getMethodDescriptor(Type.getObjectType(OBJECT), Type.getArgumentTypes(call.desc));
			return true;
		}
		if (place != Place.NEW && isCopy(call)) {
			method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, Type.getInternalName(Copies.class), "of", "(L" + OBJECT + ";)L" + OBJECT + ';', false));
			return true;
		}
		if (call.owner.equals("java/lang/Class") && call.name.equals("isAssignableFrom") && asksForDuck(method)) {
			method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, METHOD.getOwner(), "isAbove", "(Ljava/lang/Class;Ljava/lang/Class;)Z", false));
			return true;
		}
		if (call.owner.equals("java/lang/Class") && (call.name.equals("cast") || call.name.equals("isInstance")) && asksForDuck(method)) {
			String result = call.name.equals("cast") ? "L" + OBJECT + ';' : "Z";
			method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, METHOD.getOwner(), call.name, "(Ljava/lang/Class;L" + OBJECT + ";)" + result, false));
			return true;
		}
		if (world.hasFields() && FieldsByName.concerns(call) || MethodsByName.concerns(call)) {
			method.instructions.set(call, new InvokeDynamicInsnNode(call.name, withReceiver(call.owner, call.desc), BY_NAME));
			return true;
		}
		boolean isStatic = call.getOpcode() == Opcodes.INVOKESTATIC;
		String owner = call.owner;
		String name = call.name;
		boolean isInit = name.equals("<init>");

		Shape shape = isInit ? null : world.findAdded(members, owner, name, call.desc, true);
		if (shape != null) {
			Shape.Added added = shape.added(name, call.desc);
			boolean direct = !added.isVirtual() || call.getOpcode() == Opcodes.INVOKESPECIAL;
			if (place == Place.MOVED && direct && shape.loaded.name.equals(user.name)) {
				method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, home, name, added.movedDesc(), false));
			} else {
				method.instructions.set(call, new InvokeDynamicInsnNode(name, added.movedDesc(), METHOD, shape.loaded.name, call.desc, call.getOpcode()));
			}
			return true;
		}
		if (place != Place.NEW && call.getOpcode() == Opcodes.INVOKESPECIAL && !isInit) {
			Shape parent = world.findForwarding(members, owner, name, call.desc);
			if (parent != null) {
				Shape.Added own = parent.forwards.get(name + call.desc);
				method.instructions.set(call, new InvokeDynamicInsnNode(own.name(), withReceiver(user.name, call.desc), METHOD, parent.loaded.name, call.desc, call.getOpcode()));
				return true;
			}
		}
		String duck = isStatic || isInit ? null : world.isDuck(owner) ? owner : world.duckWith(members, owner, name, call.desc);
		if (duck != null) return changeDuckCall(method, call, duck);

		Members.Found found = foundUnreachable(owner, name, call.desc);
		boolean toParent = place == Place.MOVED && call.getOpcode() == Opcodes.INVOKESPECIAL && !isInit;
		if (found == null && toParent) {
			Members.Found own = members.find(owner, name, call.desc);
			if (own != null && own.has(Opcodes.ACC_PRIVATE)) {
				call.setOpcode(call.itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL);
				return true;
			}
		}
		if (found == null && !toParent) return false;
		if (place == Place.NEW && call.getOpcode() == Opcodes.INVOKESPECIAL && members.isParent(owner, user.superName) && (!isInit || isStartOfParent(method, call))) {
			// a child may do this if the parent is not completely closed
			if (found.has(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) return false;
			Shape parent = isInit ? null : world.findForwarding(members, owner, name, call.desc);
			if (parent != null) {
				// past the part of the method that would find this class again
				Shape.Added own = parent.forwards.get(name + call.desc);
				method.instructions.set(call, new InvokeDynamicInsnNode(own.name(), own.movedDesc(), METHOD, parent.loaded.name, call.desc, call.getOpcode()));
				return true;
			}
			throw new NotLiveException("It builds on " + shortName(owner) + ", which is closed after the start");
		}
		if (isInit) {
			String type = call.owner;
			removeNew(method, call);
			method.instructions.set(call, member("new", call.desc.substring(0, call.desc.length() - 1) + 'L' + type + ';', type, call.desc, Opcodes.NEW, type));
			return true;
		}
		String desc = isStatic ? call.desc : withReceiver(toParent ? user.name : owner, call.desc);
		method.instructions.set(call, member(name, desc, owner, call.desc, call.getOpcode(), toParent ? user.name : from(found)));
		return true;
	}

	/** Whether it names an added interface as a class. */
	private boolean asksForDuck(MethodNode method) {
		for (AbstractInsnNode insn : method.instructions) {
			if (insn instanceof LdcInsnNode constant && constant.cst instanceof Type type && isDuck(type)) return true;
		}
		return false;
	}

	/** Java only copies objects that were Cloneable from the start, and says no to all others. */
	private boolean isCopy(MethodInsnNode call) {
		if (call.getOpcode() != Opcodes.INVOKESPECIAL || !call.owner.equals(OBJECT) || !call.name.equals("clone")) return false;
		Shape shape = world.shape(user.name);
		return shape != null && shape.interfaces.contains(Copies.CLONEABLE);
	}

	private boolean changeDuckCall(MethodNode method, MethodInsnNode call, String duck) {
		Members.Found found = members.find(duck, call.name, call.desc);
		boolean isCopy = place != Place.LOADED && method.name.startsWith(Links.DEFAULT);
		boolean direct = call.getOpcode() == Opcodes.INVOKESPECIAL || isCopy && found != null && found.has(Opcodes.ACC_PRIVATE);
		if (!direct) {
			method.instructions.set(call, new InvokeDynamicInsnNode(call.name, withReceiver(OBJECT, call.desc), DUCK, duck, call.desc));
			return true;
		}
		// a class that really has the interface can do this by itself
		if (place == Place.NEW && !isCopy && call.owner.equals(duck)) return false;
		if (found != null && world.shape(found.owner().name) != null && world.isDuck(found.owner().name)) {
			String desc = withReceiver(OBJECT, call.desc);
			method.instructions.set(call, new InvokeDynamicInsnNode(Links.DEFAULT + call.name, desc, METHOD, found.owner().name, desc, Opcodes.INVOKESTATIC));
		} else if (found != null && world.isDuck(found.owner().name)) {
			method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, found.owner().name, Links.DEFAULT + call.name, withReceiver(OBJECT, call.desc), true));
		} else {
			method.instructions.set(call, member(call.name, withReceiver(OBJECT, call.desc), duck, call.desc, Opcodes.INVOKESPECIAL, duck));
		}
		return true;
	}

	private boolean changeField(MethodNode method, FieldInsnNode field) throws NotLiveException {
		int opcode = field.getOpcode();
		boolean isStatic = opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC;
		boolean isWrite = opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC;
		String object = isStatic ? "" : 'L' + field.owner + ';';
		String desc = isWrite ? '(' + object + field.desc + ")V" : '(' + object + ')' + field.desc;

		Shape shape = world.findAdded(members, field.owner, field.name, field.desc, false);
		if (shape != null) {
			String type = plain(Type.getType(field.desc));
			method.instructions.set(field, new InvokeDynamicInsnNode(field.name, isWrite ? '(' + object + type + ")V" : '(' + object + ')' + type, FIELD, shape.loaded.name, field.desc, opcode));
			return true;
		}
		String constant = opcode == Opcodes.GETSTATIC ? world.constantOf(members, field.owner, field.name, field.desc) : null;
		if (constant != null) {
			field.owner = constant;
			return true;
		}
		Members.Found found = foundUnreachable(field.owner, field.name, field.desc);
		if (found == null && isWrite && place != Place.NEW) {
			Members.Found target = members.find(field.owner, field.name, field.desc);
			boolean allowed = target == null || !target.has(Opcodes.ACC_FINAL)
					|| place == Place.LOADED && target.owner() == user && method.name.equals(isStatic ? "<clinit>" : "<init>");
			if (!allowed) found = target;
		}
		if (found == null) return false;
		if (isWrite && found.has(Opcodes.ACC_FINAL) && (isStatic || "java/lang/Record".equals(found.owner().superName)) && !Finals.isReady()) {
			throw new NotLiveException("It replaces " + field.name + " in " + shortName(found.owner().name) + ", which Java only allows at the start");
		}
		method.instructions.set(field, member(field.name, desc, field.owner, field.desc, opcode, from(found)));
		return true;
	}

	private boolean changeType(MethodNode method, TypeInsnNode type) throws NotLiveException {
		if (type.desc.startsWith("[")) {
			Type array = Type.getObjectType(type.desc);
			if (type.getOpcode() != Opcodes.CHECKCAST || !isDuck(array.getElementType())) return false;
			type.desc = "[".repeat(array.getDimensions()) + 'L' + OBJECT + ';';
			return true;
		}
		if (!world.isDuck(type.desc)) return false;
		switch (type.getOpcode()) {
			case Opcodes.ANEWARRAY -> type.desc = OBJECT;
			case Opcodes.CHECKCAST -> method.instructions.set(type, new InsnNode(Opcodes.NOP));
			case Opcodes.INSTANCEOF -> method.instructions.set(type, new InvokeDynamicInsnNode("isDuck", "(L" + OBJECT + ";)Z", IS_DUCK, type.desc));
			default -> throw new NotLiveException("It keeps lists of " + shortName(type.desc) + ", which Java only allows after a restart");
		}
		return true;
	}

	private boolean changeDynamic(MethodNode method, InvokeDynamicInsnNode call) throws NotLiveException {
		if (call.bsm.getOwner().equals(METHOD.getOwner())) return false;
		boolean changed = call.bsm.getOwner().equals(LAMBDAS) && changeLambda(call);
		boolean rebind = false;
		for (int i = 0; i < call.bsmArgs.length; i++) {
			if (call.bsmArgs[i] instanceof Type type && isDuck(type)) {
				if (!call.bsm.getOwner().equals(SWITCHES) || !call.bsm.getName().equals("typeSwitch")) {
					throw new NotLiveException("It sorts things by " + shortName(type.getInternalName()) + ", which Java only allows after a restart");
				}
				changeSwitch(method, call);
				return true;
			}
			if (!(call.bsmArgs[i] instanceof Handle handle) || handle.getTag() < Opcodes.H_INVOKEVIRTUAL) continue;
			if (place == Place.LOADED && handle.getOwner().equals(home) && handle.getName().startsWith(BRIDGE)) {
				call.bsmArgs[i] = Links.ADDED + handle.getName() + handle.getDesc();
				rebind = true;
				continue;
			}
			Shape shape = world.findAdded(members, handle.getOwner(), handle.getName(), handle.getDesc(), true);
			if (shape == null) {
				if (place == Place.MOVED && handle.getTag() == Opcodes.H_INVOKESPECIAL) {
					call.bsmArgs[i] = new Handle(handle.isInterface() ? Opcodes.H_INVOKEINTERFACE : Opcodes.H_INVOKEVIRTUAL,
							handle.getOwner(), handle.getName(), handle.getDesc(), handle.isInterface());
					changed = true;
				}
			} else if (!shape.loaded.name.equals(user.name) || place == Place.NEW) {
				throw new NotLiveException("It uses " + handle.getName() + " of " + shortName(handle.getOwner()) + " in a way that needs a restart");
			} else if (place == Place.MOVED) {
				call.bsmArgs[i] = new Handle(Opcodes.H_INVOKESTATIC, home, handle.getName(), shape.added(handle.getName(), handle.getDesc()).movedDesc(), false);
				changed = true;
			} else {
				call.bsmArgs[i] = Links.ADDED + handle.getName() + handle.getDesc();
				rebind = true;
			}
		}
		if (!rebind) {
			// from here on the code of the lambda is in the hidden class
			if (!Links.LAMBDAS_NEED_NAMES || place != Place.MOVED || !call.bsm.getOwner().equals(LAMBDAS) || !((Handle) call.bsmArgs[1]).getOwner().equals(home)) return changed;
			Object[] arguments = Stream.concat(Stream.of(call.bsm), Arrays.stream(call.bsmArgs)).toArray();
			method.instructions.set(call, new InvokeDynamicInsnNode(call.name, call.desc, LAMBDA, arguments));
			return true;
		}
		Object[] arguments = Stream.concat(Stream.of(call.bsm, user.name), Arrays.stream(call.bsmArgs)).toArray();
		method.instructions.set(call, new InvokeDynamicInsnNode(call.name, call.desc, REBIND, arguments));
		return true;
	}

	private static final String BRIDGE = "livemods$bridge$";

	/** Java asks only for the types it knows. Where a switch asks for an added interface, the link asks instead. */
	private void changeSwitch(MethodNode method, InvokeDynamicInsnNode call) {
		List<String> ducks = new ArrayList<>();
		Object[] labels = call.bsmArgs.clone();
		for (int i = 0; i < labels.length; i++) {
			if (labels[i] instanceof Type type && isDuck(type)) {
				ducks.add(i + " " + type.getInternalName());
				// nothing is ever a Void, so Java never picks this case
				labels[i] = Type.getType(Void.class);
			}
		}
		Object[] arguments = Stream.concat(Stream.of(call.bsm, String.join(",", ducks)), Arrays.stream(labels)).toArray();
		method.instructions.set(call, new InvokeDynamicInsnNode(call.name, call.desc, TYPE_SWITCH, arguments));
	}

	/** Java checks the types of lambdas itself. Where it would look for an added interface, it gets a plain object. */
	private boolean changeLambda(InvokeDynamicInsnNode call) throws NotLiveException {
		Type erased = (Type) call.bsmArgs[0];
		Handle target = (Handle) call.bsmArgs[1];
		Type exact = (Type) call.bsmArgs[2];
		Type[] erasedTypes = erased.getArgumentTypes();
		Type[] exactTypes = exact.getArgumentTypes();
		boolean[] plain = new boolean[exactTypes.length];
		boolean any = false;
		for (int i = 0; i < plain.length; i++) any |= plain[i] = isDuck(exactTypes[i]) && !erasedTypes[i].equals(exactTypes[i]);
		boolean plainResult = isDuck(exact.getReturnType()) && !erased.getReturnType().equals(exact.getReturnType());
		if (!any && !plainResult && !needsBridge(target)) return false;

		boolean isNew = target.getTag() == Opcodes.H_NEWINVOKESPECIAL;
		boolean isStatic = target.getTag() == Opcodes.H_INVOKESTATIC;
		Type[] captured = Type.getArgumentTypes(call.desc);
		List<Type> parameters = new ArrayList<>(List.of(Type.getArgumentTypes(target.getDesc())));
		if (!isStatic && !isNew) parameters.add(0, Type.getObjectType(target.getOwner()));
		for (int i = 0; i < parameters.size(); i++) {
			if (i < captured.length) {
				parameters.set(i, captured[i]);
			} else if (plain[i - captured.length] || isDuck(parameters.get(i)) && !parameters.get(i).equals(exactTypes[i - captured.length])) {
				parameters.set(i, Type.getObjectType(OBJECT));
			}
		}
		Type result = isNew ? Type.getObjectType(target.getOwner()) : Type.getReturnType(target.getDesc());
		Type givenResult = plainResult ? Type.getObjectType(OBJECT) : result;

		MethodNode bridge = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, BRIDGE + home.hashCode() + '$' + bridges.size() + '$' + target.getName().replaceAll("[<>]", ""),
				Type.getMethodDescriptor(givenResult, parameters.toArray(Type[]::new)), null, null);
		if (isNew) {
			bridge.instructions.add(new TypeInsnNode(Opcodes.NEW, target.getOwner()));
			bridge.instructions.add(new InsnNode(Opcodes.DUP));
		}
		int slot = 0;
		for (Type parameter : parameters) {
			bridge.instructions.add(new VarInsnNode(parameter.getOpcode(Opcodes.ILOAD), slot));
			slot += parameter.getSize();
		}
		int opcode = switch (target.getTag()) {
			case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
			case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
			case Opcodes.H_INVOKESPECIAL, Opcodes.H_NEWINVOKESPECIAL -> Opcodes.INVOKESPECIAL;
			default -> Opcodes.INVOKEVIRTUAL;
		};
		bridge.instructions.add(new MethodInsnNode(opcode, target.getOwner(), target.getName(), target.getDesc(), target.isInterface()));
		bridge.instructions.add(new InsnNode(givenResult.getOpcode(Opcodes.IRETURN)));
		bridge.maxLocals = slot;
		bridge.maxStack = slot + 2;
		bridges.add(bridge);
		if (place != Place.LOADED) change(bridge);

		for (int i = 0; i < plain.length; i++) {
			if (plain[i]) exactTypes[i] = Type.getObjectType(OBJECT);
		}
		boolean isInterface = place != Place.MOVED && (user.access & Opcodes.ACC_INTERFACE) != 0;
		call.bsmArgs[1] = new Handle(Opcodes.H_INVOKESTATIC, home, bridge.name, bridge.desc, isInterface);
		call.bsmArgs[2] = Type.getMethodType(plainResult ? givenResult : exact.getReturnType(), exactTypes);
		return true;
	}

	private boolean needsBridge(Handle target) {
		String owner = target.getOwner();
		if (owner.startsWith("[")) return false;
		if (target.getTag() != Opcodes.H_INVOKESTATIC && world.isDuck(owner)) return true;
		Shape shape = world.findAdded(members, owner, target.getName(), target.getDesc(), true);
		if (shape != null) return place == Place.NEW || !shape.loaded.name.equals(user.name) || shape.added(target.getName(), target.getDesc()).isVirtual();
		if (target.getTag() != Opcodes.H_INVOKESTATIC && target.getTag() != Opcodes.H_NEWINVOKESPECIAL && world.duckWith(members, owner, target.getName(), target.getDesc()) != null) return true;
		if (foundUnreachable(owner, target.getName(), target.getDesc()) != null) return true;
		if (place != Place.MOVED || target.getTag() != Opcodes.H_INVOKESPECIAL) return false;
		Members.Found found = members.find(owner, target.getName(), target.getDesc());
		return found == null || !found.has(Opcodes.ACC_PRIVATE);
	}

	/** @return the member if this code may not use it without help, otherwise null */
	private Members.Found foundUnreachable(String owner, String name, String desc) {
		if (owner.startsWith("[")) return null;
		if (place == Place.NEW && !byMixin) return world.findWidened(members, owner, name, desc);
		Members.Found found = members.find(owner, name, desc);
		if (place == Place.NEW) return found != null && found.has(Opcodes.ACC_PRIVATE) && !found.owner().name.equals(user.name) ? found : world.findWidened(members, owner, name, desc);
		return found == null || members.reachable(user, place == Place.MOVED, owner, found) ? null : found;
	}

	/** The class whose rights are needed for a member. */
	private String from(Members.Found member) {
		boolean inherited = place != Place.NEW && member.has(Opcodes.ACC_PROTECTED) && members.isParent(member.owner().name, user.name);
		return inherited ? user.name : member.owner().name;
	}

	private static InvokeDynamicInsnNode member(String name, String type, String owner, String desc, int opcode, String from) {
		return new InvokeDynamicInsnNode(name, type, MEMBER, owner, desc, opcode, from);
	}

	/** Whether this is the {@code super(...)} of a constructor and not a new object of the same class. */
	static boolean isStartOfParent(MethodNode method, MethodInsnNode call) {
		if (!method.name.equals("<init>")) return false;
		int open = 0;
		for (AbstractInsnNode insn = method.instructions.getFirst(); insn != call; insn = insn.getNext()) {
			if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW && type.desc.equals(call.owner)) open++;
			if (insn instanceof MethodInsnNode other && other.name.equals("<init>") && other.owner.equals(call.owner)) open--;
		}
		return open == 0;
	}

	/** The link makes the object, so the code must not start with an empty one. */
	private void removeNew(MethodNode method, MethodInsnNode call) throws NotLiveException {
		int open = 1;
		boolean frames = false;
		for (AbstractInsnNode insn = call.getPrevious(); insn != null; insn = insn.getPrevious()) {
			frames |= insn instanceof FrameNode;
			if (insn instanceof MethodInsnNode other && other.name.equals("<init>") && other.owner.equals(call.owner)) {
				open++;
			} else if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW && type.desc.equals(call.owner) && --open == 0) {
				AbstractInsnNode copy = insn.getNext();
				if (copy == null || copy.getOpcode() != Opcodes.DUP || frames && place == Place.NEW) break;
				method.instructions.remove(copy);
				method.instructions.remove(insn);
				return;
			}
		}
		throw new NotLiveException("It creates " + shortName(call.owner) + " in a way that needs a restart");
	}

	/** Java checks what comes out of an added field, and does not find the interface there. */
	private String plain(Type type) {
		if (type.getSort() == Type.ARRAY && isDuck(type.getElementType())) return "[".repeat(type.getDimensions()) + 'L' + OBJECT + ';';
		return isDuck(type) ? 'L' + OBJECT + ';' : type.getDescriptor();
	}

	private boolean isDuck(Type type) {
		return type.getSort() == Type.OBJECT && world.isDuck(type.getInternalName());
	}

	private static String withReceiver(String owner, String desc) {
		return "(L" + owner + ';' + desc.substring(1);
	}

	static String shortName(String type) {
		return type.substring(type.lastIndexOf('/') + 1).replace('$', '.');
	}
}
