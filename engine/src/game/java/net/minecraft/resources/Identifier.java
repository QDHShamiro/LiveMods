package net.minecraft.resources;

/** The same as {@link net.minecraft.class_2960} for the Fabric API of Minecraft 26.1 and later. */
public record Identifier(String namespace, String path) implements Comparable<Identifier> {
	public static Identifier fromNamespaceAndPath(String namespace, String path) {
		return new Identifier(namespace, path);
	}

	@Override
	public int compareTo(Identifier other) {
		return toString().compareTo(other.toString());
	}
}
