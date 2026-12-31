package dev.qdhshamiro.livemods.engine.boost;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Arrays;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * For mods that look up their own static methods by name, like {@code Room.class.getDeclaredMethod("count")}. A loaded
 * class does not have them, so they get the one next to it. Methods of an object would need that object as an argument
 * there, so those stay unknown.
 */
final class MethodsByName {
	static final String FIND = "getDeclaredMethod";
	private static final String FIND_DESC = "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;";
	private static final MethodHandle SEARCH;

	static {
		try {
			SEARCH = MethodHandles.lookup().findStatic(MethodsByName.class, "search", MethodType.methodType(Method.class, NoSuchMethodException.class, Class.class, String.class, Class[].class));
		} catch (ReflectiveOperationException e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	private MethodsByName() {
	}

	static boolean concerns(Mentions mentions) {
		return mentions.members().contains(FIND + FIND_DESC);
	}

	static boolean concerns(MethodInsnNode call) {
		return call.owner.equals("java/lang/Class") && call.name.equals(FIND) && call.desc.equals(FIND_DESC);
	}

	/** @param original what the code would call without added methods. It stays in charge of all others */
	static MethodHandle link(MethodHandle original) {
		return MethodHandles.catchException(original.asFixedArity(), NoSuchMethodException.class, SEARCH.asFixedArity());
	}

	private static Method search(NoSuchMethodException problem, Class<?> owner, String name, Class<?>[] arguments) throws NoSuchMethodException {
		Shape shape = Shape.of(owner);
		if (shape == null || shape.code == null) throw problem;
		Type[] wanted = arguments == null ? new Type[0] : Arrays.stream(arguments).map(Type::getType).toArray(Type[]::new);
		for (Shape.Added added : shape.methods.values()) {
			if (added.isStatic() && added.name().equals(name) && Arrays.equals(Type.getArgumentTypes(added.desc()), wanted)) return shape.code.lookupClass().getDeclaredMethod(name, arguments);
		}
		throw problem;
	}
}
