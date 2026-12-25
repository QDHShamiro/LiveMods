package dev.qdhshamiro.livemods.engine.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

/** The Gson here is as old as the one of Minecraft 1.19.2, which knows nothing about records. */
class JsonTest {
	private record Inner(String name, List<Inner> more) {
	}

	private record Outer(@SerializedName("full_name") String name, long size, boolean draft, Map<String, Inner> inner) {
	}

	private record Strict(String name) {
		private Strict {
			Objects.requireNonNull(name);
		}
	}

	@Test
	void recordsComeBackAsTheyWere() {
		Outer outer = new Outer("a/b", 1L << 40, true, Map.of("x", new Inner("in", List.of(new Inner("deep", List.of())))));
		assertEquals(outer, Json.SHORT.fromJson(Json.SHORT.toJson(outer), Outer.class));
		assertEquals(outer, Json.PRETTY.fromJson(Json.PRETTY.toJson(outer), Outer.class));
		assertEquals("{\"full_name\":\"n\",\"size\":2,\"draft\":false}", Json.SHORT.toJson(new Outer("n", 2, false, null)));
	}

	@Test
	void whatIsMissingIsEmpty() {
		assertEquals(new Outer(null, 0, false, null), Json.SHORT.fromJson("{\"other\":[1,{}],\"size\":null}", Outer.class));
		assertNull(Json.SHORT.fromJson("null", Outer.class));
	}

	@Test
	void nonsenseIsNoCrash() {
		assertThrows(JsonParseException.class, () -> Json.SHORT.fromJson("[]", Outer.class));
		assertThrows(JsonParseException.class, () -> Json.SHORT.fromJson("{\"size\":\"big\"}", Outer.class));
		assertThrows(JsonParseException.class, () -> Json.SHORT.fromJson("{}", Strict.class));
	}
}
