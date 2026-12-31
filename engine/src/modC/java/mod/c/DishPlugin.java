package mod.c;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Adds a value to an enum the way Crawl does: it writes the value into the hidden method that lists all of them. */
public final class DishPlugin implements IMixinConfigPlugin {
	private static final String NAME = "CAKE";

	@Override
	public void preApply(String targetClassName, ClassNode target, String mixinClassName, IMixinInfo mixin) {
		String desc = 'L' + target.name + ';';
		for (MethodNode method : target.methods) {
			if (method.name.equals("<clinit>")) {
				method.instructions.insert(create(target.name, desc));
				method.maxStack = Math.max(method.maxStack, 4);
			} else if (method.desc.equals("()[" + desc) && !method.name.equals("values")) {
				list(method, target.name, desc);
				method.maxStack += 4;
			}
		}
		target.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ENUM, NAME, desc, null, null));
	}

	private static InsnList create(String owner, String desc) {
		InsnList code = new InsnList();
		code.add(new TypeInsnNode(Opcodes.NEW, owner));
		code.add(new InsnNode(Opcodes.DUP));
		code.add(new LdcInsnNode(NAME));
		code.add(new InsnNode(Opcodes.ICONST_2));
		code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, "<init>", "(Ljava/lang/String;I)V", false));
		code.add(new FieldInsnNode(Opcodes.PUTSTATIC, owner, NAME, desc));
		return code;
	}

	private static void list(MethodNode method, String owner, String desc) {
		for (AbstractInsnNode insn : method.instructions.toArray()) {
			if (insn.getOpcode() != Opcodes.ANEWARRAY) continue;
			method.instructions.set(insn.getPrevious(), new IntInsnNode(Opcodes.BIPUSH, 3));
			InsnList more = new InsnList();
			more.add(new InsnNode(Opcodes.DUP));
			more.add(new InsnNode(Opcodes.ICONST_2));
			more.add(new FieldInsnNode(Opcodes.GETSTATIC, owner, NAME, desc));
			more.add(new InsnNode(Opcodes.AASTORE));
			method.instructions.insert(insn, more);
		}
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void postApply(String targetClassName, ClassNode target, String mixinClassName, IMixinInfo mixin) {
	}
}
