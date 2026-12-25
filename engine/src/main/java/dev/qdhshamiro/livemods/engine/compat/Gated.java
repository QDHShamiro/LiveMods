package dev.qdhshamiro.livemods.engine.compat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import dev.qdhshamiro.livemods.engine.owner.ModOwners;

/**
 * For libraries that call a handler through a type of their own, from more places than is worth a mixin each. The handler
 * goes in wrapped and asks for its switch at every call.
 */
public final class Gated {
	private Gated() {
	}

	/** @return the handler itself if it does not look like a callback */
	@SuppressWarnings("unchecked")
	public static <T> T handler(T handler) {
		if (handler == null) return null;
		Class<?>[] types = handler.getClass().getInterfaces();
		if (types.length != 1) return handler;
		for (Method method : types[0].getMethods()) {
			if (method.getDeclaringClass() == types[0] && !method.isDefault() && method.getReturnType() != void.class) return handler;
		}
		return (T) Proxy.newProxyInstance(handler.getClass().getClassLoader(), types, (proxy, method, values) -> {
			if (method.getDeclaringClass() == Object.class) {
				return switch (method.getName()) {
					case "equals" -> proxy == values[0];
					case "hashCode" -> System.identityHashCode(proxy);
					default -> handler.toString();
				};
			}
			if (!ModOwners.isOn(handler)) return null;
			method.setAccessible(true);
			try {
				return method.invoke(handler, values);
			} catch (InvocationTargetException e) {
				throw e.getCause();
			}
		});
	}
}
