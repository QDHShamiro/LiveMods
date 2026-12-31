package dev.qdhshamiro.livemods.mixin;

import java.util.IdentityHashMap;
//? if >=1.21.2
import java.util.List;
import java.util.Map;

//? if >=1.20.3
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
//? else
//import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
//? if >=1.21.2
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
//? if >=26.1
//import net.minecraft.core.component.DataComponentLookup;
import net.minecraft.resources.ResourceKey;
//? if >=1.21.2
import net.minecraft.tags.TagKey;

//? if >=1.21.2
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qdhshamiro.livemods.part.LateRegistries;
//? if >=1.21.2
import dev.qdhshamiro.livemods.part.WorldRegistries;

/** Opens for mods that join late, and closes again without what the game only does once. */
@Mixin(MappedRegistry.class)
//? if >=1.21.2
abstract class MappedRegistryMixin<T> implements LateRegistries.Closable, WorldRegistries.Reopened {
//? else
//abstract class MappedRegistryMixin<T> implements LateRegistries.Closable {
	@Shadow
	private boolean frozen;
	/** Values that wait for their name. The game drops the map when it closes the list. */
	@Shadow
	private Map<T, Holder.Reference<T>> unregisteredIntrusiveHolders;
	@Shadow
	@Final
	private Map<T, Holder.Reference<T>> byValue;
	@Shadow
	@Final
	//? if >=1.20.3
	private Reference2IntMap<T> toId;
	//? else
	//private Object2IntMap<T> toId;
	//? if >=1.21.2 {
	@Shadow
	@Final
	private Map<TagKey<T>, HolderSet.Named<T>> frozenTags;
	/** Also has those that something else has named, but that never came. */
	@Shadow
	@Final
	private Map<ResourceKey<T>, Holder.Reference<T>> byKey;
	/** Data packs add to it while it is open once more. */
	@Unique
	private boolean livemods$isReopened;
	//?}
	//? if >=26.1 {
	/*@Shadow
	@Final
	private it.unimi.dsi.fastutil.objects.ObjectList<Holder.Reference<T>> byId;
	@Shadow
	private DataComponentLookup<T> componentLookup;
	*///?}
	@Unique
	private boolean livemods$hasWaiting;
	@Unique
	private boolean livemods$wasClosed;

	@Shadow
	public abstract Registry<T> freeze();

	//? if >=1.21.2 {
	@Shadow
	public abstract void bindAllTagsToEmpty();

	@Shadow
	abstract void refreshTagsInHolders();
	//?}

	/** A mod can load resources in the middle of its start, and that closes all lists. They still have to take what comes after it. */
	@Inject(method = "freeze", at = @At("HEAD"), cancellable = true)
	@SuppressWarnings("unchecked")
	private void livemods$closing(CallbackInfoReturnable<Registry<T>> info) {
		if (!frozen && livemods$wasClosed && LateRegistries.isOpenAgain(this)) {
			info.setReturnValue((Registry<T>) (Object) this);
			return;
		}
		if (!frozen) livemods$hasWaiting = unregisteredIntrusiveHolders != null;
		livemods$wasClosed = true;
	}

	//? if >=1.19.3 {
	@Inject(method = "validateWrite()V", at = @At("HEAD"))
	private void livemods$writes(CallbackInfo info) {
		livemods$open();
	}
	//?}

	@Inject(method = "validateWrite(Lnet/minecraft/resources/ResourceKey;)V", at = @At("HEAD"))
	private void livemods$adds(ResourceKey<T> key, CallbackInfo info) {
		livemods$open();
	}

	@Inject(method = "createIntrusiveHolder", at = @At("HEAD"))
	private void livemods$creates(T value, CallbackInfoReturnable<Holder.Reference<T>> info) {
		livemods$open();
	}

	//? if >=1.21.2 {
	@Override
	public void livemods$reopen() {
		frozen = false;
		livemods$isReopened = true;
	}

	@Override
	public boolean livemods$isOpenAgain() {
		return livemods$isReopened;
	}

	/** A list that is read for the first time has no tags before it closes. */
	@ModifyExpressionValue(method = "freeze", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/MappedRegistry$TagSet;isBound()Z"))
	private boolean livemods$mayHaveTags(boolean hasTags) {
		return hasTags && !livemods$isReopened;
	}

	@Inject(method = "freeze", at = @At("RETURN"))
	private void livemods$closed(CallbackInfoReturnable<Registry<T>> info) {
		livemods$isReopened = false;
	}

	@Override
	public void livemods$finish() {
		if (!livemods$isReopened) return;
		livemods$isReopened = false;
		byValue.forEach((value, holder) -> {
			if (!holder.isBound()) ((HolderAccess) holder).livemods$bindValue(value);
		});
		for (HolderSet.Named<T> tag : frozenTags.values()) {
			TagAccess access = (TagAccess) tag;
			if (access.livemods$contents() != null) access.livemods$bind(access.livemods$contents().stream().filter(each -> ((Holder<?>) each).isBound()).toList());
		}
		byKey.values().removeIf(holder -> !holder.isBound());
		livemods$bindRest();
		frozen = true;
	}

	/** Something may have named a tag that no data pack has. */
	@Unique
	private void livemods$bindRest() {
		for (HolderSet.Named<T> tag : frozenTags.values()) {
			TagAccess access = (TagAccess) tag;
			if (access.livemods$contents() == null) access.livemods$bind(List.of());
		}
		refreshTagsInHolders();
	}
	//?}

	@Unique
	private void livemods$open() {
		if (!frozen || !LateRegistries.open(this)) return;
		frozen = false;
		if (livemods$hasWaiting) unregisteredIntrusiveHolders = new IdentityHashMap<>();
	}

	@Override
	public boolean livemods$isOpen() {
		return !frozen;
	}

	@Override
	public boolean livemods$has(Object value) {
		return byValue.containsKey(value);
	}

	/** The old value also keeps the name, some code may still have it in its hands. */
	@SuppressWarnings("unchecked")
	@Override
	public void livemods$replace(Object old, Object next) {
		Holder.Reference<T> holder = byValue.get(old);
		//? if >=1.19.3
		((HolderAccess) holder).livemods$bindValue(next);
		//? else
		//((HolderAccess) holder).livemods$bind(holder.key(), next);
		byValue.put((T) next, holder);
		toId.put((T) next, toId.getInt(old));
	}

	@Override
	public void livemods$close() {
		if (frozen) return;
		if (!livemods$wasClosed) {
			//? if >=1.21.2
			bindAllTagsToEmpty();
			freeze();
			return;
		}
		unregisteredIntrusiveHolders = null;
		//? if >=1.19.3 {
		byValue.forEach((value, holder) -> {
			// one that has its value may also be here under an old one
			if (!holder.isBound()) ((HolderAccess) holder).livemods$bindValue(value);
		});
		//?}
		//? if >=1.21.2
		livemods$bindRest();
		//? if >=26.1
		//componentLookup = new DataComponentLookup<>(byId);
		frozen = true;
	}
}
