package dev.qdhshamiro.livemods.mixin;

//? if >=1.21.2 {
import net.minecraft.core.MappedRegistry;
//?}
//? if >=26.1 {
/*import net.minecraft.resources.RegistryLoadTask;
*///?} else if >=1.21.2 {
import net.minecraft.resources.RegistryDataLoader;
//?}
//? if >=1.21.2 {

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.qdhshamiro.livemods.part.WorldRegistries;

/** The lists of an open world take what new mods bring. */
//? if >=26.1
//@Mixin(RegistryLoadTask.class)
//? else
@Mixin(RegistryDataLoader.RegistryData.class)
abstract class RegistryLoaderMixin {
	//? if >=26.1
	//@ModifyExpressionValue(method = "<init>", at = @At(value = "NEW", target = "net/minecraft/core/MappedRegistry"))
	//? else
	@ModifyExpressionValue(method = "create", at = @At(value = "NEW", target = "net/minecraft/core/MappedRegistry"))
	private MappedRegistry<?> livemods$goOn(MappedRegistry<?> fresh) {
		return WorldRegistries.goOn(fresh);
	}
}
//?}
