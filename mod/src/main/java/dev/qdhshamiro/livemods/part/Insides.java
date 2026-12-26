package dev.qdhshamiro.livemods.part;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/** Fabric API has registries without a way to take something out again. */
final class Insides {
	private Insides() {
	}

	/**
	 * @param thing null for the static fields
	 * @return what the fields of this class and of those it extends hold
	 */
	static List<Object> fields(Class<?> type, Object thing) {
		List<Object> values = new ArrayList<>();
		for (Class<?> each = type; each != null && each != Object.class; each = each.getSuperclass()) {
			for (Field field : each.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers()) != (thing == null) || field.getType().isPrimitive() || !field.trySetAccessible()) continue;
				try {
					Object value = field.get(thing);
					if (value != null) values.add(value);
				} catch (IllegalAccessException e) {
					throw new IllegalStateException(e);
				}
			}
		}
		return values;
	}
}
