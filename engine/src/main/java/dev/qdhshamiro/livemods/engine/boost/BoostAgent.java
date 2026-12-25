package dev.qdhshamiro.livemods.engine.boost;

import java.lang.instrument.Instrumentation;

/** Java starts this in its own class loader, so the key to loaded classes has to be handed over through the system properties. */
public final class BoostAgent {
	static final String KEY = "livemods.boost";

	private BoostAgent() {
	}

	public static void agentmain(String arguments, Instrumentation instrumentation) {
		System.getProperties().put(KEY, instrumentation);
	}
}
