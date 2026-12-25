package net.minecraft;

/** Stands in for the class of the same name, so that the real event code of Fabric API runs in the mini game. */
public record class_2960(String namespace, String path) implements Comparable<class_2960> {
	public static class_2960 method_60655(String namespace, String path) {
		return new class_2960(namespace, path);
	}

	@Override
	public int compareTo(class_2960 other) {
		return toString().compareTo(other.toString());
	}
}
