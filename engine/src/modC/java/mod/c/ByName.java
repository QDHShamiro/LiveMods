package mod.c;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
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

	public static boolean change(Class<?> type, String name, Object owner, boolean from, boolean to) throws ReflectiveOperationException {
		VarHandle field = MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findVarHandle(type, name, boolean.class);
		return field.compareAndSet(owner, from, to);
	}

	/** Reads a static number and writes it back one higher. */
	public static int next(Class<?> type, String name) throws Throwable {
		MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
		int now = (int) lookup.findStaticGetter(type, name, int.class).invoke();
		lookup.findStaticSetter(type, name, int.class).invoke(now + 1);
		return now;
	}

	public static void setInt(Class<?> type, String name, Object owner, int value) throws ReflectiveOperationException {
		find(type, name).setInt(owner, value);
	}

	public static Object call(Class<?> owner, String name, String argument) throws ReflectiveOperationException {
		java.lang.reflect.Method method = owner.getDeclaredMethod(name, String.class);
		method.setAccessible(true);
		return method.invoke(null, argument);
	}
}
