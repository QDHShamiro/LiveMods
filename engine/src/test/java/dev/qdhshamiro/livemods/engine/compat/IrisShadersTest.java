package dev.qdhshamiro.livemods.engine.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.BitSet;
import java.util.List;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pbr.TextureInfoCache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.qdhshamiro.livemods.engine.gate.Gates;

class IrisShadersTest {
	private final IrisShaders part = new IrisShaders();

	@BeforeEach
	void fresh() {
		Iris.DONE.clear();
	}

	@Test
	void shaderGoesBeforeIrisDoes() throws ReflectiveOperationException {
		part.beforeOff(gates("iris"));
		part.after(gates("iris"), false);
		assertEquals(List.of("destroy"), Iris.DONE);
	}

	@Test
	void shaderComesBackWithoutOldTextures() throws ReflectiveOperationException {
		TextureInfoCache.INSTANCE.getInfo(7);
		part.after(gates("sodium", "iris"), true);
		assertEquals(List.of("clear", "destroy", "load"), Iris.DONE);
		assertEquals(0, TextureInfoCache.INSTANCE.size());
	}

	@Test
	void otherModsDoNotTouchShaders() throws ReflectiveOperationException {
		part.beforeOff(gates("sodium"));
		part.after(gates("sodium"), true);
		assertEquals(List.of(), Iris.DONE);
	}

	private static BitSet gates(String... mods) {
		BitSet gates = new BitSet();
		for (String mod : mods) gates.set(Gates.gateOf(mod));
		return gates;
	}
}
