package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.2 {
import net.minecraft.client.renderer.ShaderManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
//?}

//? if >=26.3 {
/*@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$PostChainCache")
*///?} else if >=1.21.2 {
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$CompilationCache")
//?}
//? if >=1.21.2 {
public interface ShadersAccess {
	/** The shaders the game has read while it loaded. */
	@Accessor("configs")
	ShaderManager.Configs livemods$shaders();

	@Mutable
	@Accessor("configs")
	void livemods$use(ShaderManager.Configs shaders);
}
//?}
