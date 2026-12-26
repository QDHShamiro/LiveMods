package dev.qdhshamiro.livemods.engine.compat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;


import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.event.SwitchableEvent;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import dev.qdhshamiro.livemods.engine.util.Json;

/**
 * Some libraries call other mods without the events of Fabric API. For the ones that do it with plain lists there is a
 * file in {@code assets/livemods/libraries} that says where they are.
 */
public final class Libraries implements SwitchBoard.Part {
	private static final List<String> FILES = List.of("malilib", "architectury", "creativecore", "puzzleslib", "xaerolib");
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final Set<String> CHANGED = ConcurrentHashMap.newKeySet();

	/**
	 * Everything is written as {@code class#field.field.method}. What a version of the library does not have is left out.
	 *
	 * @param lists        objects whose lists hold the callbacks
	 * @param after        has to run when they changed
	 * @param missed       collections and what the library calls on their entries once at the start of the game
	 * @param missedEvents events that fire once at the start of the game
	 * @param closed       fields that are true once the library takes nothing more, and what it calls then
	 */
	record Library(List<String> lists, String after, List<String> missed, List<String> missedEvents, List<String> closed) {
		Library {
			lists = lists == null ? List.of() : lists;
			missed = missed == null ? List.of() : missed;
			missedEvents = missedEvents == null ? List.of() : missedEvents;
			closed = closed == null ? List.of() : closed;
		}
	}

	private record Place(Object holder, Field field) {
		Object get() throws IllegalAccessException {
			return field.get(holder);
		}
	}

	/** @param all the whole list in its old order, {@code left} what is still in there while some mods are off */
	private record Thinned(List<Object> all, List<Object> left) {
	}

	private final List<Library> libraries;
	private final Supplier<?> game;
	private final Map<Object, Map<Field, Thinned>> thinned = new IdentityHashMap<>();

	/** @param game what events at the start of the game want to have */
	public Libraries(Supplier<?> game) {
		this(FILES.stream().map(Libraries::read).toList(), game);
	}

	Libraries(List<Library> libraries, Supplier<?> game) {
		this.libraries = libraries;
		this.game = game;
	}

	private static Library read(String name) {
		try (InputStream file = Libraries.class.getResourceAsStream("/assets/livemods/libraries/" + name + ".json");
				Reader text = new InputStreamReader(file, StandardCharsets.UTF_8)) {
			return Json.SHORT.fromJson(text, Library.class);
		} catch (IOException e) {
			throw new IllegalStateException(name, e);
		}
	}

	@Override
	public String name() {
		return "libraries";
	}

	@Override
	public void starting(BitSet gates) throws ReflectiveOperationException {
		for (Library library : libraries) {
			for (String path : library.closed()) open(path);
		}
	}

	/** Until the new mods have started. */
	private static void open(String path) throws ReflectiveOperationException {
		int dot = path.lastIndexOf('.');
		Place closed = place(path.substring(0, dot));
		if (closed == null || !(boolean) closed.get()) return;
		closed.field().set(closed.holder(), false);
		LiveLoader.afterStart(() -> {
			try {
				call(closed.holder(), path.substring(dot + 1));
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(path + " stays open", e);
			}
		});
	}

	@Override
	public void joined(BitSet gates) throws ReflectiveOperationException {
		for (Library library : libraries) {
			for (String path : library.missed()) {
				Place entries = place(path.substring(0, path.lastIndexOf('.')));
				if (entries == null) continue;
				Object value = entries.get();
				Collection<?> all = value instanceof Map<?, ?> map ? map.values() : (Collection<?>) value;
				for (Object entry : List.copyOf(all)) {
					if (ModOwners.isFrom(entry, gates)) call(entry, path.substring(path.lastIndexOf('.') + 1));
				}
			}
			for (String path : library.missedEvents()) {
				Place event = place(path);
				if (event != null && event.get() instanceof SwitchableEvent switchable && switchable.livemods$concerns(gates)) fire(event.field(), switchable.livemods$only(gates));
			}
		}
	}

	@Override
	public void after(BitSet gates, boolean on) throws ReflectiveOperationException {
		for (Library library : libraries) {
			boolean concerned = false;
			for (Place list : lists(library)) concerned |= thin(list, gates);
			if (!concerned || library.after() == null) continue;
			int dot = library.after().lastIndexOf('.');
			Place place = place(library.after().substring(0, dot));
			if (place != null) call(place.get(), library.after().substring(dot + 1));
		}
	}

	/** @return how many callbacks of this mod the libraries would call now */
	public int callbacks(int gate) throws ReflectiveOperationException {
		int count = 0;
		for (Library library : libraries) {
			for (Place list : lists(library)) count += (int) ((List<?>) list.get()).stream().filter(entry -> ModOwners.ofObject(entry) == gate).count();
		}
		return count;
	}

	private static List<Place> lists(Library library) throws ReflectiveOperationException {
		List<Place> lists = new ArrayList<>();
		for (String path : library.lists()) {
			Place place = place(path);
			Object holder = place == null ? null : place.get();
			if (holder == null) continue;
			for (Field field : holder.getClass().getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) continue;
				field.setAccessible(true);
				Place list = new Place(holder, field);
				if (list.get() instanceof ArrayList) lists.add(list);
			}
		}
		return lists;
	}

	/** Puts a new list in instead of changing the old one, because another thread can be in the middle of it. */
	private boolean thin(Place list, BitSet gates) throws IllegalAccessException {
		List<?> now = (List<?>) list.get();
		Map<Field, Thinned> ofHolder = thinned.computeIfAbsent(list.holder(), any -> new HashMap<>());
		Thinned before = ofHolder.get(list.field());
		List<Object> all = before == null ? new ArrayList<>(now) : merge(before, now);
		if (all.stream().noneMatch(entry -> ModOwners.isFrom(entry, gates))) return false;
		List<Object> left = new ArrayList<>(all);
		left.removeIf(entry -> !ModOwners.isOn(entry));
		list.field().set(list.holder(), new ArrayList<>(left));
		if (left.size() == all.size()) ofHolder.remove(list.field());
		else ofHolder.put(list.field(), new Thinned(all, left));
		return true;
	}

	/** Others went on adding and removing in the meantime. */
	private static List<Object> merge(Thinned before, List<?> now) {
		Set<Object> left = identitySet(before.left());
		Set<Object> still = identitySet(now);
		List<Object> all = new ArrayList<>(before.all());
		all.removeIf(entry -> left.contains(entry) && !still.contains(entry));
		for (Object entry : now) {
			if (!left.contains(entry)) all.add(entry);
		}
		return all;
	}

	private static Set<Object> identitySet(Collection<?> entries) {
		Set<Object> set = Collections.newSetFromMap(new IdentityHashMap<>());
		set.addAll(entries);
		return set;
	}

	/** Once for every place, mods are switched again and again. */
	private static void changed(String path) {
		if (CHANGED.add(path)) LOG.warn("{} is not there in this version of the library, what mods put there stays on", path);
	}

	/** @return null if the library is not there or looks different in this version */
	private static Place place(String path) throws ReflectiveOperationException {
		int hash = path.indexOf('#');
		Class<?> type;
		try {
			type = Class.forName(path.substring(0, hash), false, Libraries.class.getClassLoader());
		} catch (ClassNotFoundException notThere) {
			return null;
		}
		Place place = null;
		for (String name : path.substring(hash + 1).split("\\.")) {
			Object holder = place == null ? null : place.get();
			if (place != null && holder == null) return null;
			try {
				Field field = (holder == null ? type : holder.getClass()).getDeclaredField(name);
				field.setAccessible(true);
				place = new Place(holder, field);
			} catch (NoSuchFieldException otherVersion) {
				changed(path);
				return null;
			}
		}
		return place;
	}

	private static void call(Object target, String name) throws ReflectiveOperationException {
		Method method;
		try {
			method = target.getClass().getMethod(name);
		} catch (NoSuchMethodException otherVersion) {
			changed(target.getClass().getName() + "#" + name);
			return;
		}
		method.setAccessible(true);
		run(method, target);
	}

	/** The type of the listeners is only written in the field of the event, as in {@code Event<Runnable>}. */
	private void fire(Field event, Object listeners) throws ReflectiveOperationException {
		for (Class<?> type : listeners.getClass().getInterfaces()) {
			for (Method method : type.getMethods()) {
				if (!Modifier.isAbstract(method.getModifiers())) continue;
				Object[] values = method.getParameterCount() == 0 ? new Object[0] : new Object[] {game.get()};
				method.setAccessible(true);
				run(method, listeners, values);
				return;
			}
		}
		throw new NoSuchMethodException("listeners of " + event);
	}

	/** An error of the mod is more useful than one of the reflection. */
	private static void run(Method method, Object target, Object... values) throws ReflectiveOperationException {
		try {
			method.invoke(target, values);
		} catch (InvocationTargetException e) {
			if (e.getCause() instanceof RuntimeException own) throw own;
			throw e;
		}
	}
}
