package dev.qdhshamiro.livemods.engine.boost;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Does what {@code Object.clone} does, for objects that a mod has made Cloneable while the game runs. */
public final class Copies {
	static final String CLONEABLE = "java/lang/Cloneable";

	private Copies() {
	}

	/** @return a second object of the same class with the same values, without running a constructor */
	public static Object of(Object original) throws ReflectiveOperationException {
		Object copy = empty(original.getClass());
		for (Class<?> type = original.getClass(); type != Object.class; type = type.getSuperclass()) {
			for (Field field : type.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) continue;
				field.setAccessible(true);
				field.set(copy, field.get(original));
			}
			Shape shape = Shape.of(type);
			if (shape == null) continue;
			for (Slots slots : shape.slots) slots.copy(original, copy);
		}
		return copy;
	}

	/** Found by name, because javac warns about everyone who says it directly. */
	private static Object empty(Class<?> type) throws ReflectiveOperationException {
		Class<?> unsafe = Class.forName("sun.misc.Unsafe");
		Field instance = unsafe.getDeclaredField("theUnsafe");
		instance.setAccessible(true);
		Method allocate = unsafe.getMethod("allocateInstance", Class.class);
		return allocate.invoke(instance.get(null), type);
	}
}
