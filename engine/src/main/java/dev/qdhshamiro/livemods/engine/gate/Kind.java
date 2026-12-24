package dev.qdhshamiro.livemods.engine.gate;

import java.util.HashMap;
import java.util.Map;

/** The ways a mixin can reach into a class, and what a switched off hook of that kind has to do instead. */
public enum Kind {
	INJECT("Inject"),
	MODIFY_ARGS("ModifyArgs"),
	MODIFY_ARG("ModifyArg"),
	MODIFY_CONSTANT("ModifyConstant"),
	MODIFY_VARIABLE("ModifyVariable"),
	MODIFY_EXPRESSION_VALUE("ModifyExpressionValue"),
	MODIFY_RECEIVER("ModifyReceiver"),
	MODIFY_RETURN_VALUE("ModifyReturnValue"),
	WRAP_OPERATION("WrapOperation"),
	WRAP_METHOD("WrapMethod"),
	WRAP_WITH_CONDITION("WrapWithCondition"),
	REDIRECT("Redirect"),
	/** A whole method was replaced, with or without the annotation. */
	OVERWRITE(null),
	/** The mixin adds a method that overrides one of a superclass, so the game calls it. */
	OVERRIDE(null),
	/** An injector this engine has never heard of. */
	UNKNOWN(null);

	private static final Map<String, Kind> BY_ANNOTATION = new HashMap<>();

	static {
		for (Kind kind : values()) {
			if (kind.annotation != null) BY_ANNOTATION.put(kind.annotation, kind);
		}
	}

	private final String annotation;

	Kind(String annotation) {
		this.annotation = annotation;
	}

	/** @param desc descriptor of an annotation, for example {@code Lorg/spongepowered/asm/mixin/injection/Inject;} */
	public static Kind ofAnnotation(String desc) {
		if (!desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !desc.contains("/mixinextras/")) return null;
		return BY_ANNOTATION.get(desc.substring(desc.lastIndexOf('/') + 1, desc.length() - 1));
	}
}
