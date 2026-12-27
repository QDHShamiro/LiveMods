package dev.qdhshamiro.livemods.engine.boot;

import java.util.List;
import java.util.function.Supplier;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.IExtensionRegistry;
import org.spongepowered.asm.transformers.TreeTransformer;

/**
 * Stands where Mixin was in the loader and passes every call on. Some mods hook into that place and expect there what
 * Mixin puts there, so this is a {@link TreeTransformer} too.
 */
public final class Relay extends TreeTransformer implements IMixinTransformer {
	/** What happens around every call. */
	@FunctionalInterface
	public interface Around {
		/** @param name of the class that the loader is loading, null for other calls */
		Object call(String name, Supplier<Object> work);
	}

	private final IMixinTransformer next;
	private final Around around;

	public Relay(Object next, Around around) {
		this.next = (IMixinTransformer) next;
		this.around = around;
	}

	@SuppressWarnings("unchecked") // what comes out is what the work has made
	private <T> T pass(String name, Supplier<T> work) {
		return (T) around.call(name, work::get);
	}

	@Override
	public String getName() {
		return getClass().getName();
	}

	@Override
	public boolean isDelegationExcluded() {
		return true;
	}

	@Override
	public byte[] transformClassBytes(String name, String transformedName, byte[] code) {
		return pass(name, () -> next.transformClassBytes(name, transformedName, code));
	}

	@Override
	public byte[] transformClass(MixinEnvironment environment, String name, byte[] code) {
		return pass(null, () -> next.transformClass(environment, name, code));
	}

	@Override
	public boolean transformClass(MixinEnvironment environment, String name, ClassNode node) {
		return pass(null, () -> next.transformClass(environment, name, node));
	}

	@Override
	public boolean couldTransformClass(MixinEnvironment environment, String name) {
		return pass(null, () -> next.couldTransformClass(environment, name));
	}

	@Override
	public byte[] generateClass(MixinEnvironment environment, String name) {
		return pass(null, () -> next.generateClass(environment, name));
	}

	@Override
	public boolean generateClass(MixinEnvironment environment, String name, ClassNode node) {
		return pass(null, () -> next.generateClass(environment, name, node));
	}

	@Override
	public boolean computeFramesForClass(MixinEnvironment environment, String name, ClassNode node) {
		return pass(null, () -> next.computeFramesForClass(environment, name, node));
	}

	@Override
	public List<String> reload(String mixinClass, ClassNode node) {
		return pass(null, () -> next.reload(mixinClass, node));
	}

	@Override
	public void audit(MixinEnvironment environment) {
		pass(null, () -> {
			next.audit(environment);
			return null;
		});
	}

	@Override
	public IExtensionRegistry getExtensions() {
		return pass(null, next::getExtensions);
	}
}
