package dev.qdhshamiro.livemods.engine.compat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.service.MixinService;

import dev.qdhshamiro.livemods.engine.board.SwitchBoard;
import dev.qdhshamiro.livemods.engine.event.SwitchableEvent;
import dev.qdhshamiro.livemods.engine.gate.Gates;
import dev.qdhshamiro.livemods.engine.load.LibraryRest;
import dev.qdhshamiro.livemods.engine.load.LiveLoader;
import dev.qdhshamiro.livemods.engine.owner.ModOwners;
import dev.qdhshamiro.livemods.engine.util.Json;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

/**
 * Some libraries call other mods without the events of Fabric API. For the ones that do it with plain lists there is a
 * file in {@code assets/livemods/libraries} that says where they are.
 */
public final class Libraries implements SwitchBoard.Part {
	private static final List<String> FILES = List.of("malilib", "architectury", "creativecore", "puzzleslib", "xaerolib", "iceberg", "glitchcore", "supermartijn642corelib", "papyrus", "owo", "bookshelf", "create", "frozenlib");
	private static final ILogger LOG = MixinService.getService().getLogger("livemods");
	private static final Set<String> CHANGED = ConcurrentHashMap.newKeySet();

	/**
	 * Everything is written as {@code class#field.field.method}. What a version of the library does not have is left out.
	 *
	 * @param lists        objects whose lists hold the callbacks
	 * @param after        has to run when they changed
	 * @param missed       collections and what the library calls on their entries once at the start of the game
	 * @param missedEvents events that fire once at the start of the game
	 * @param closed       fields that are true once the library takes nothing more, and what it calls then, if anything
	 * @param settings     collections of settings, and what reads one of them once at the start of the game
	 * @param finished     maps that the library makes unchangeable when it needs them, with spaces between them, by the field that is true from then on
	 * @param again        what the library does once with all that the mods have brought
	 * @param services     what the library finds in the jars of the mods once at the start of the game
	 * @param plugins      what the library asks of other mods while the game fills its lists
	 */
	record Library(List<String> lists, String after, List<String> missed, List<String> missedEvents, List<String> closed, List<String> settings, Map<String, String> finished,
			List<Again> again, List<Services> services, List<Plugins> plugins) {
		Library {
			lists = lists == null ? List.of() : lists;
			missed = missed == null ? List.of() : missed;
			missedEvents = missedEvents == null ? List.of() : missedEvents;
			closed = closed == null ? List.of() : closed;
			settings = settings == null ? List.of() : settings;
			finished = finished == null ? Map.of() : finished;
			again = again == null ? List.of() : again;
			services = services == null ? List.of() : services;
			plugins = plugins == null ? List.of() : plugins;
		}
	}

	/**
	 * A static method that runs again for new mods.
	 *
	 * @param after  the entrypoints of the mods that run before it, like {@code main}
	 * @param rest   whether only what comes after the library has started the mods counts, see {@link LibraryRest}
	 * @param news   the static map with everything it goes through, it sees only the new things there
	 * @param always whether even a library that has just come cannot do it in time by itself
	 */
	record Again(String after, String call, boolean rest, String news, boolean always) {
	}

	/**
	 * Mods name a class in their jar, and the library starts one object of each.
	 *
	 * @param found  a static supplier that remembers them all
	 * @param forget the method of the supplier after which it looks again
	 * @param start  the class whose constructor takes one of them and starts it
	 */
	record Services(String found, String forget, String start) {
		private Collection<?> all() throws ReflectiveOperationException {
			Place place = place(found);
			return place == null ? List.of() : (Collection<?>) ((Supplier<?>) place.get()).get();
		}

		private Constructor<?> starter() throws ClassNotFoundException {
			for (Constructor<?> each : Class.forName(start, true, Libraries.class.getClassLoader()).getDeclaredConstructors()) {
				if (each.getParameterCount() == 1) return each;
			}
			throw new IllegalStateException(start + " looks different in this version of the library");
		}
	}

	/**
	 * Entrypoints with several methods. The library calls each one at a time that is long over when a mod joins later.
	 *
	 * @param key   under which mods name them
	 * @param type  of the entrypoints, with a {@code #} at its end
	 * @param calls the methods in the order of the game
	 */
	record Plugins(String key, String type, List<String> calls) {
	}

	private record Place(Object holder, Field field) {
		Object get() throws IllegalAccessException {
			return field.get(holder);
		}

		List<Object> entries() throws IllegalAccessException {
			return List.copyOf(get() instanceof Map<?, ?> map ? map.values() : (Collection<?>) get());
		}
	}

	/** @param all the whole list in its old order, {@code left} what is still in there while some mods are off */
	private record Thinned(List<Object> all, List<Object> left) {
	}

	private final List<Library> libraries;
	private final Supplier<?> game;
	private final Map<Object, Map<Field, Thinned>> thinned = new IdentityHashMap<>();
	/** Settings that were there before the new mods started. */
	private final Map<String, Set<Object>> known = new HashMap<>();
	/** The maps of libraries as they were before the new mods started. */
	private final Map<String, LibraryNews> news = new HashMap<>();
	/** The classes that libraries had found before the new mods started. */
	private final Map<Services, Set<String>> served = new HashMap<>();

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
		known.clear();
		news.clear();
		served.clear();
		for (Library library : libraries) {
			for (Again again : library.again()) {
				Map<?, ?> all = again.news() != null && runs(again.news(), gates) ? map(again) : null;
				if (all != null) news.put(again.news(), new LibraryNews(all));
			}
			for (Map.Entry<String, String> each : library.finished().entrySet()) {
				if (runs(each.getKey(), gates)) goOn(each.getKey(), each.getValue());
			}
			for (Services services : library.services()) {
				if (runs(services.found(), gates)) served.put(services, services.all().stream().map(each -> each.getClass().getName()).collect(Collectors.toSet()));
			}
			for (String path : library.closed()) {
				if (runs(path, gates)) open(path);
			}
			for (String path : library.settings()) {
				Place settings = runs(path, gates) ? place(before(path)) : null;
				if (settings != null) known.put(path, identitySet(settings.entries()));
			}
		}
	}

	/** A library that joins just now does everything by itself, and its classes must not start before it does. */
	static boolean runs(String path, BitSet gates) {
		Class<?> type = type(path);
		if (type == null) return false;
		int gate = ModOwners.of(type);
		return gate < 0 || !gates.get(gate);
	}

	private static Map<?, ?> map(Again again) throws ReflectiveOperationException {
		Place all = place(again.news());
		return all == null ? null : (Map<?, ?>) all.get();
	}

	/** The library finishes the map again when it needs it the next time. */
	private static void goOn(String path, String maps) throws ReflectiveOperationException {
		Place finished = place(path);
		if (finished == null || !(boolean) finished.get()) return;
		for (String map : maps.split(" ")) {
			Place all = place(map);
			if (all == null) return;
			all.field().set(all.holder(), LibraryNews.copy((Map<?, ?>) all.get()));
		}
		finished.field().set(finished.holder(), false);
	}

	/** Until the new mods have started. */
	private static void open(String path) throws ReflectiveOperationException {
		boolean calls = path.indexOf('.', path.indexOf('#')) >= 0;
		Place closed = place(calls ? before(path) : path);
		if (closed == null || !(boolean) closed.get()) return;
		closed.field().set(closed.holder(), false);
		LiveLoader.afterStart(() -> {
			try {
				if (calls) call(closed.holder(), last(path));
				else closed.field().set(closed.holder(), true);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(path + " stays open", e);
			}
		});
	}

	@Override
	public void started(BitSet gates, String key) throws ReflectiveOperationException {
		for (Library library : libraries) {
			for (Again again : library.again()) {
				if (!key.equals(again.after()) || type(again.call()) == null || !again.always() && !runs(again.call(), gates)) continue;
				LibraryNews fresh = news.get(again.news());
				if (fresh == null) repeat(again);
				else fresh.only(() -> repeat(again));
			}
			if (key.equals("preLaunch")) {
				for (Plugins plugins : library.plugins()) ask(plugins, gates);
			}
			if (!key.equals("main")) continue;
			for (Services services : library.services()) {
				if (served.containsKey(services)) serve(services, served.get(services), gates);
			}
		}
	}

	private static void ask(Plugins plugins, BitSet gates) throws ReflectiveOperationException {
		if (!runs(plugins.type(), gates)) return;
		List<?> fresh = FabricLoader.getInstance().getEntrypointContainers(plugins.key(), type(plugins.type())).stream().map(EntrypointContainer::getEntrypoint).filter(each -> ModOwners.isFrom(each, gates)).toList();
		for (String name : plugins.calls()) {
			for (Object each : fresh) call(each, name);
		}
	}

	private static void serve(Services services, Set<String> known, BitSet gates) throws ReflectiveOperationException {
		Place found = place(services.found());
		if (found == null) return;
		call(found.get(), services.forget());
		for (Object each : services.all()) {
			// a new copy of a mod has the same names again
			if (known.contains(each.getClass().getName()) && !ModOwners.isFrom(each, gates)) continue;
			Constructor<?> starter = services.starter();
			starter.setAccessible(true);
			try {
				starter.newInstance(each);
			} catch (InvocationTargetException e) {
				if (e.getCause() instanceof RuntimeException own) throw own;
				throw e;
			}
		}
	}

	private static void repeat(Again again) throws ReflectiveOperationException {
		Class<?> type = type(again.call());
		String name = again.call().substring(again.call().indexOf('#') + 1);
		try {
			MethodHandle code = again.rest() ? LibraryRest.of(type, name) : MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findStatic(type, name, MethodType.methodType(void.class));
			code.invokeExact();
		} catch (NoSuchMethodException otherVersion) {
			changed(again.call());
		} catch (RuntimeException | Error | ReflectiveOperationException e) {
			throw e;
		} catch (Throwable e) {
			throw new IllegalStateException(again.call(), e);
		}
	}

	/** A new copy of a mod starts with nothing. Some libraries sort what they have by the mod. */
	@Override
	public void retired(BitSet gates) throws ReflectiveOperationException {
		Set<String> mods = gates.stream().mapToObj(Gates::nameOf).map(gone -> gone.substring(0, gone.lastIndexOf('#'))).collect(Collectors.toSet());
		for (Library library : libraries) {
			for (Again again : library.again()) {
				Map<?, ?> all = again.news() == null || type(again.news()) == null ? null : map(again);
				if (all != null) all.keySet().removeIf(mods::contains);
			}
		}
	}

	@Override
	public void joined(BitSet gates) throws ReflectiveOperationException {
		for (Library library : libraries) {
			for (String path : library.missed()) {
				Place all = place(before(path));
				if (all == null) continue;
				for (Object entry : all.entries()) {
					if (ModOwners.isFrom(entry, gates)) call(entry, last(path));
				}
			}
			for (String path : library.settings()) {
				Place all = known.containsKey(path) ? place(before(path)) : null;
				if (all == null) continue;
				for (Object entry : all.entries()) {
					if (!known.get(path).contains(entry)) call(all.holder(), last(path), entry, FabricLoader.getInstance().getConfigDir());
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
			Place place = place(before(library.after()));
			if (place != null) call(place.get(), last(library.after()));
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

	private static String before(String path) {
		return path.substring(0, path.lastIndexOf('.'));
	}

	private static String last(String path) {
		return path.substring(path.lastIndexOf('.') + 1);
	}

	/** Does not start the class. */
	private static Class<?> type(String path) {
		try {
			return Class.forName(path.substring(0, path.indexOf('#')), false, Libraries.class.getClassLoader());
		} catch (ClassNotFoundException notThere) {
			return null;
		}
	}

	/** @return null if the library is not there or looks different in this version */
	private static Place place(String path) throws ReflectiveOperationException {
		Class<?> type = type(path);
		if (type == null) return null;
		Place place = null;
		for (String name : path.substring(path.indexOf('#') + 1).split("\\.")) {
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

	private static void call(Object target, String name, Object... values) throws ReflectiveOperationException {
		Method method = Stream.of(target.getClass().getMethods()).filter(each -> each.getName().equals(name) && each.getParameterCount() == values.length).findFirst().orElse(null);
		if (method == null) {
			changed(target.getClass().getName() + "#" + name);
			return;
		}
		method.setAccessible(true);
		run(method, target, values);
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
