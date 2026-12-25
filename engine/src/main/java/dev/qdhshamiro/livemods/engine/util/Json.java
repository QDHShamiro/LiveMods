package dev.qdhshamiro.livemods.engine.util;

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

/** Reads and writes JSON with the Gson of the game. The one of Minecraft 1.19.2 cannot fill records, so they are filled here. */
public final class Json {
	/** For everything that is not read by people. */
	public static final Gson SHORT = new GsonBuilder().registerTypeAdapterFactory(new Records()).create();
	/** For files. */
	public static final Gson PRETTY = SHORT.newBuilder().setPrettyPrinting().create();

	private Json() {
	}

	private static final class Records implements TypeAdapterFactory {
		@Override
		public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
			return type.getRawType().isRecord() ? new Filled<>(gson, type) : null;
		}
	}

	private record Part(int place, RecordComponent component, TypeAdapter<Object> adapter) {
	}

	/** Something that is missing is null, 0 or false, as in every other class. */
	private static final class Filled<T> extends TypeAdapter<T> {
		private final Map<String, Part> parts = new LinkedHashMap<>();
		private final Constructor<?> constructor;
		private final Object[] empty;

		@SuppressWarnings("unchecked")
		Filled(Gson gson, TypeToken<T> type) {
			RecordComponent[] components = type.getRawType().getRecordComponents();
			empty = new Object[components.length];
			for (int i = 0; i < components.length; i++) {
				RecordComponent component = components[i];
				component.getAccessor().setAccessible(true);
				SerializedName name = component.getAccessor().getAnnotation(SerializedName.class);
				TypeAdapter<Object> adapter = (TypeAdapter<Object>) gson.getAdapter(TypeToken.get(component.getGenericType()));
				parts.put(name == null ? component.getName() : name.value(), new Part(i, component, adapter));
				if (component.getType().isPrimitive()) empty[i] = Array.get(Array.newInstance(component.getType(), 1), 0);
			}
			try {
				constructor = type.getRawType().getDeclaredConstructor(Stream.of(components).map(RecordComponent::getType).toArray(Class<?>[]::new));
				constructor.setAccessible(true);
			} catch (NoSuchMethodException e) {
				throw new IllegalStateException(e);
			}
		}

		@Override
		@SuppressWarnings("unchecked")
		public T read(JsonReader in) throws IOException {
			if (in.peek() == JsonToken.NULL) {
				in.nextNull();
				return null;
			}
			Object[] values = empty.clone();
			in.beginObject();
			while (in.hasNext()) {
				Part part = parts.get(in.nextName());
				if (part == null) {
					in.skipValue();
					continue;
				}
				Object value = part.adapter.read(in);
				if (value != null) values[part.place] = value;
			}
			in.endObject();
			try {
				return (T) constructor.newInstance(values);
			} catch (InvocationTargetException e) {
				throw new JsonParseException("Not a " + constructor.getDeclaringClass().getSimpleName(), e.getCause());
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}

		@Override
		public void write(JsonWriter out, T record) throws IOException {
			if (record == null) {
				out.nullValue();
				return;
			}
			out.beginObject();
			for (Map.Entry<String, Part> part : parts.entrySet()) {
				out.name(part.getKey());
				try {
					part.getValue().adapter.write(out, part.getValue().component.getAccessor().invoke(record));
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			}
			out.endObject();
		}
	}
}
