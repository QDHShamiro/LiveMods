package dev.qdhshamiro.livemods.engine.boost;

/** The name of a mixin config in the jar of a mod. {@code compatibility} is the Mixin version it was made for. */
public record MixinFile(String name, String modId, int compatibility) {
}
