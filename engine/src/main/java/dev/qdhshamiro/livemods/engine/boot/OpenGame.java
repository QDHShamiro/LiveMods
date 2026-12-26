package dev.qdhshamiro.livemods.engine.boot;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/**
 * Makes the classes of the game public, not final and with public constructors while they are loaded, and lets children
 * replace their methods. Java never lets anybody change that later, and a mod that joins the running game may need it.
 * Code that worked before still does.
 */
public final class OpenGame {
	private static final List<String> MORE_GAME = List.of("com.mojang.blaze3d.", "com.mojang.renderpearl.", "com.mojang.math.", "com.mojang.realmsclient.");
	private static final int VISIBLE = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE;
	/**
	 * What the methods of the game are called before 26.1. Every name is there only once, so nothing can replace such a
	 * method by accident. Names that people chose, in newer versions and in mods, may be the same in a parent and a child.
	 */
	private static final String UNIQUE = "method_";
	/** Internal names. Classes that were loaded too early for this are not in here. */
	private static final Set<String> OPENED = ConcurrentHashMap.newKeySet();

	private OpenGame() {
	}

	/** Steps between the loader and Mixin. */
	static void watch() throws ReflectiveOperationException {
		String entry = FabricLoaderImpl.INSTANCE.getGameProvider().getEntrypoint();
		String game = entry.substring(0, entry.indexOf('.', entry.indexOf('.') + 1) + 1);
		Object loader = loader();
		Field field = transformer(loader);
		Object mixin = field.get(loader);
		field.set(loader, Proxy.newProxyInstance(IMixinTransformer.class.getClassLoader(), new Class<?>[] {IMixinTransformer.class}, (proxy, method, arguments) -> {
			Object result;
			try {
				result = method.invoke(mixin, arguments);
			} catch (InvocationTargetException e) {
				throw e.getCause();
			}
			if (method.getName().equals("transformClassBytes") && result instanceof byte[] code) {
				String name = (String) arguments[0];
				if ((name.startsWith(game) || MORE_GAME.stream().anyMatch(name::startsWith))) {
					open(code);
					OPENED.add(name.replace('.', '/'));
				}
			}
			return result;
		}));
	}

	/** @return the part of the class loader that knows {@link #transformer} */
	public static Object loader() throws ReflectiveOperationException {
		ClassLoader game = FabricLauncherBase.getLauncher().getTargetClassLoader();
		Field delegate = game.getClass().getDeclaredField("delegate");
		delegate.setAccessible(true);
		return delegate.get(game);
	}

	/** The loader gives every class to Mixin through this field. */
	public static Field transformer(Object loader) throws NoSuchFieldException {
		Field field = loader.getClass().getDeclaredField("mixinTransformer");
		field.setAccessible(true);
		return field;
	}

	/** @param name internal name of a class */
	public static boolean isOpen(String name) {
		return OPENED.contains(name);
	}

	/**
	 * Changes only a few flags in place, because this runs for every class of the game.
	 *
	 * @return whether something was closed
	 */
	public static boolean open(byte[] code) {
		ClassReader reader = new ClassReader(code);
		int before = reader.getAccess();
		int access = before | Opcodes.ACC_PUBLIC;
		boolean isEnum = (access & Opcodes.ACC_ENUM) != 0;
		// Java only takes a class as a record if it is final, and nobody may add to an enum
		if (!isEnum && !"java/lang/Record".equals(reader.getSuperName())) access &= ~Opcodes.ACC_FINAL;
		boolean changed = access != before;
		if (changed) write(code, reader.header, access);
		if (isEnum) return changed;
		boolean isInterface = (access & Opcodes.ACC_INTERFACE) != 0;

		char[] buffer = new char[reader.getMaxStringLength()];
		int at = reader.header + 6;
		at += 2 + 2 * reader.readUnsignedShort(at);
		for (boolean methods : new boolean[] {false, true}) {
			int count = reader.readUnsignedShort(at);
			at += 2;
			for (int i = 0; i < count; i++) {
				int flags = reader.readUnsignedShort(at);
				int open = methods ? open(flags, reader.readUTF8(at + 2, buffer), isInterface) : flags;
				if (open != flags) {
					write(code, at, open);
					changed = true;
				}
				int attributes = reader.readUnsignedShort(at + 6);
				at += 8;
				for (int j = 0; j < attributes; j++) at += 6 + reader.readInt(at + 2);
			}
		}
		return changed;
	}

	private static int open(int flags, String method, boolean isInterface) {
		if (method.equals("<init>")) return flags & ~VISIBLE | Opcodes.ACC_PUBLIC;
		int open = flags & ~Opcodes.ACC_FINAL;
		boolean isClosed = (flags & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_STATIC)) == 0;
		return isClosed && !isInterface && method.startsWith(UNIQUE) ? open & ~Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED : open;
	}

	private static void write(byte[] code, int at, int value) {
		code[at] = (byte) (value >> 8);
		code[at + 1] = (byte) value;
	}
}
