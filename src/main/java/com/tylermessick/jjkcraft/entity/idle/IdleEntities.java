package com.tylermessick.jjkcraft.entity.idle;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Idle Transfiguration entity types: the Transfigured Human minion and the Soul Isomer missile. Never saved. */
public final class IdleEntities {
    private IdleEntities() {}

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, JjkCraft.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<TransfiguredHuman>> TRANSFIGURED_HUMAN = ENTITIES.register("transfigured_human",
            () -> EntityType.Builder.<TransfiguredHuman>of(TransfiguredHuman::new, MobCategory.MISC).sized(0.8f, 1.85f).eyeHeight(1.45f)
                    .clientTrackingRange(10).noSave().noSummon().build(JjkCraft.id("transfigured_human").toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<SoulIsomer>> SOUL_ISOMER = ENTITIES.register("soul_isomer",
            () -> EntityType.Builder.<SoulIsomer>of(SoulIsomer::new, MobCategory.MISC).sized(1.0f, 1.0f)
                    .clientTrackingRange(10).updateInterval(1).noSave().noSummon().fireImmune().build(JjkCraft.id("soul_isomer").toString()));

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(TRANSFIGURED_HUMAN.get(), TransfiguredHuman.attributes().build()));
    }
}
