package dev.qdhshamiro.livemods.engine.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.BitSet;
import java.util.Map;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.gate.Gates;

/**
 * With a shader Iris draws the whole world itself and keeps large pictures on the graphics card. It gives them back before
 * it goes off, and loads the shader again when it comes back. The settings of the player are not touched.
 */
public final class IrisShaders implements SwitchBoard.Part {
	private static final String IRIS = "iris";
	private static final String MAIN = "net.irisshaders.iris.Iris";

	@Override
	public String name() {
		return "shaders";
	}

	@Override
	public void beforeOff(BitSet gates) throws ReflectiveOperationException {
		if (concerns(gates)) call(MAIN, "destroyEverything");
	}

	@Override
	public void after(BitSet gates, boolean on) throws ReflectiveOperationException {
		if (!on || !concerns(gates)) return;
		forgetTextures();
		call("net.irisshaders.iris.pbr.texture.PBRTextureManager", "clear");
		call(MAIN, "reload");
	}

	/** The game has deleted textures meanwhile and given their numbers to others. */
	private static void forgetTextures() throws ReflectiveOperationException {
		try {
			((Map<?, ?>) field("net.irisshaders.iris.pbr.TextureInfoCache", "cache")).clear();
		} catch (ClassNotFoundException e) {
			// since 26.4 Iris asks the game every time
		}
	}

	private static boolean concerns(BitSet gates) {
		return gates.get(Gates.gateOf(IRIS));
	}

	private static Object field(String type, String name) throws ReflectiveOperationException {
		Class<?> owner = Class.forName(type);
		Field field = owner.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(owner.getField("INSTANCE").get(null));
	}

	/** Static, or on the only one there is. */
	private static void call(String type, String name) throws ReflectiveOperationException {
		Class<?> owner = Class.forName(type);
		Method method = owner.getDeclaredMethod(name);
		method.setAccessible(true);
		try {
			method.invoke(Modifier.isStatic(method.getModifiers()) ? null : owner.getField("INSTANCE").get(null));
		} catch (InvocationTargetException e) {
			throw new IllegalStateException(e.getCause());
		}
	}
}
