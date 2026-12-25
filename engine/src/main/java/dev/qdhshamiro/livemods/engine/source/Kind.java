package dev.qdhshamiro.livemods.engine.source;

/** What a project is, and what each source calls it. */
public enum Kind {
	MOD("mod", "fabric", 6, ".jar"),
	RESOURCE_PACK("resourcepack", "minecraft", 12, ".zip"),
	SHADER("shader", "iris", 6552, ".zip");

	final String modrinth;
	final String loader;
	final int curseForge;
	final String ending;

	Kind(String modrinth, String loader, int curseForge, String ending) {
		this.modrinth = modrinth;
		this.loader = loader;
		this.curseForge = curseForge;
		this.ending = ending;
	}
}
