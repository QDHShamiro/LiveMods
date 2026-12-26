package dev.qdhshamiro.livemods.part;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
//? if >=1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//? else
//import net.minecraft.core.Registry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.Player;

import dev.qdhshamiro.livemods.mixin.AttributeSupplierAccess;

/** The game wrote down what each creature has, like health and speed, before the new mods came. It crashes if one asks for something else. */
public final class MissedAttributes extends LatePart {
	@Override
	public String name() {
		return "attributes";
	}

	@Override
	void tell(Minecraft client, BitSet mods) {
		AttributeSupplier living = LivingEntity.createLivingAttributes().build();
		AttributeSupplier mob = Mob.createMobAttributes().build();
		AttributeSupplier player = Player.createAttributes().build();
		for (EntityType<?> type : types()) {
			if (!DefaultAttributes.hasSupplier(type)) continue;
			AttributeSupplier known = supplier(type);
			// only a player has luck, and only a mob looks for others
			add(known, known.hasAttribute(Attributes.LUCK) ? player : known.hasAttribute(Attributes.FOLLOW_RANGE) ? mob : living);
		}
	}

	private static Iterable<EntityType<?>> types() {
		//? if >=1.19.3
		return BuiltInRegistries.ENTITY_TYPE;
		//? else
		//return Registry.ENTITY_TYPE;
	}

	@SuppressWarnings("unchecked")
	private static AttributeSupplier supplier(EntityType<?> type) {
		return DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
	}

	/** What a creature has already keeps its value. */
	private static void add(AttributeSupplier known, AttributeSupplier now) {
		AttributeSupplierAccess creature = (AttributeSupplierAccess) known;
		Map<Object, AttributeInstance> all = new HashMap<>(((AttributeSupplierAccess) now).livemods$attributes());
		all.putAll(creature.livemods$attributes());
		if (all.size() > creature.livemods$attributes().size()) creature.livemods$attributes(all);
	}
}
