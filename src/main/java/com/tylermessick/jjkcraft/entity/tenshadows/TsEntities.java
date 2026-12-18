package com.tylermessick.jjkcraft.entity.tenshadows;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Ten Shadows shikigami entity types (hitboxes from the reviewed models). Never saved; summoned only by the technique. */
public final class TsEntities {
    private TsEntities() {}

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, JjkCraft.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<DivineDog>> DIVINE_DOG = ENTITIES.register("divine_dog",
            () -> EntityType.Builder.<DivineDog>of(DivineDog::new, MobCategory.MISC).sized(1.1f, 1.9f).eyeHeight(1.55f)
                    .clientTrackingRange(10).noSave().noSummon().build(JjkCraft.id("divine_dog").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<DivineDog>> DIVINE_DOG_TOTALITY = ENTITIES.register("divine_dog_totality",
            () -> EntityType.Builder.<DivineDog>of(DivineDog::new, MobCategory.MISC).sized(1.8f, 3.0f).eyeHeight(2.5f)
                    .clientTrackingRange(10).noSave().noSummon().build(JjkCraft.id("divine_dog_totality").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<Nue>> NUE = ENTITIES.register("nue",
            () -> EntityType.Builder.<Nue>of(Nue::new, MobCategory.MISC).sized(1.6f, 2.4f).eyeHeight(1.9f)
                    .clientTrackingRange(10).updateInterval(1).noSave().noSummon().build(JjkCraft.id("nue").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<Toad>> TOAD = ENTITIES.register("toad",
            () -> EntityType.Builder.<Toad>of(Toad::new, MobCategory.MISC).sized(2.0f, 1.2f).eyeHeight(0.9f)
                    .clientTrackingRange(10).updateInterval(1).noSave().noSummon().build(JjkCraft.id("toad").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<MaxElephant>> MAX_ELEPHANT = ENTITIES.register("max_elephant",
            () -> EntityType.Builder.<MaxElephant>of(MaxElephant::new, MobCategory.MISC).sized(2.0f, 3.1f).eyeHeight(2.6f)
                    .clientTrackingRange(10).noSave().noSummon().build(JjkCraft.id("max_elephant").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<ShadowRabbit>> SHADOW_RABBIT = ENTITIES.register("shadow_rabbit",
            () -> EntityType.Builder.<ShadowRabbit>of(ShadowRabbit::new, MobCategory.MISC).sized(0.4f, 0.5f).eyeHeight(0.4f)
                    .clientTrackingRange(8).noSave().noSummon().build(JjkCraft.id("shadow_rabbit").toString()));

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, TsEntities::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent e) {
        e.put(DIVINE_DOG.get(), DivineDog.attributes().build());
        e.put(DIVINE_DOG_TOTALITY.get(), DivineDog.totalityAttributes().build());
        e.put(NUE.get(), Nue.attributes().build());
        e.put(TOAD.get(), Toad.attributes().build());
        e.put(MAX_ELEPHANT.get(), MaxElephant.attributes().build());
        e.put(SHADOW_RABBIT.get(), ShadowRabbit.attributes().build());
    }
}
