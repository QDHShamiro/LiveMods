package mod.c;

import java.lang.reflect.Field;

/** Uses fields that only others know. */
public final class ByName {
	private ByName() {
	}

	private static Field find(Class<?> type, String name) throws NoSuchFieldException {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	public static Object get(Class<?> type, String name, Object owner) throws ReflectiveOperationException {
		return find(type, name).get(owner);
	}

	public static long getLong(Class<?> type, String name, Object owner) throws ReflectiveOperationException {
		return find(type, name).getLong(owner);
	}

	public static void set(Class<?> type, String name, Object owner, Object value) throws ReflectiveOperationException {
		find(type, name).set(owner, value);
	}

	public static void setInt(Class<?> type, String name, Object owner, int value) throws ReflectiveOperationException {
		find(type, name).setInt(owner, value);
	}
}
