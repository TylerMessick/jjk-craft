package com.tylermessick.jjkcraft.entity.curse;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The 30 curse entity types (Build spec section 6). Every curse is a {@link CurseEntity}; its stats, spawning, attacks
 * and drops come from data/jjkcraft/jjkcraft/curse/<id>.json and its behaviour from {@link CurseBehaviors} (the
 * data's "ai"). One line per curse: id, hitbox width, height. Owners edit only their own lines.
 */
public final class CurseEntities {
    private CurseEntities() {}

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, JjkCraft.MOD_ID);
    public static final Map<String, DeferredHolder<EntityType<?>, EntityType<CurseEntity>>> TYPES = new LinkedHashMap<>();

    static {
        // Grade 4
        curse("fly_head", 0.6f, 0.6f);
        curse("crawling_mouth", 1.2f, 0.6f);
        curse("grass_lurker", 1.0f, 0.8f);
        curse("jar_head", 0.8f, 1.4f);
        curse("lamp_moth", 0.9f, 0.9f);
        curse("drain_eye", 0.8f, 0.8f);
        // Grade 3
        curse("roppongi_lump", 1.6f, 1.8f);
        curse("hospital_hand", 1.0f, 2.4f);
        curse("stair_crawler", 1.4f, 1.0f);
        curse("bus_stop_mother", 1.0f, 2.6f);
        curse("mirror_twin", 0.6f, 1.9f);
        curse("school_bell", 1.2f, 1.6f);
        // Grade 2
        curse("smile_curse", 0.9f, 2.4f);
        curse("bridge_weeper", 1.2f, 2.8f);
        curse("rail_centipede", 1.6f, 1.2f);
        curse("well_mouth", 1.8f, 1.6f);
        curse("doll_choir", 1.6f, 1.6f);
        curse("fog_tailor", 1.0f, 2.6f);
        // Grade 1
        curse("prism_serpent", 2.0f, 2.0f);
        curse("tunnel_maw", 2.6f, 2.6f);
        curse("hanging_shrine", 1.6f, 3.2f);
        curse("crowd_of_hands", 2.4f, 2.2f);
        curse("kiln_father", 1.8f, 3.0f);
        curse("orchard_widow", 1.4f, 3.2f);
        // Special
        curse("finger_bearer", 2.2f, 3.4f, FingerBearer::new);
        curse("grave_bloom", 2.4f, 3.0f);
        curse("night_parade_herald", 1.4f, 3.6f);
        curse("shibuya_conductor", 1.2f, 3.2f);
        curse("veil_keeper", 1.6f, 3.4f);
        curse("wanderer_of_ruin", 1.6f, 3.0f);
        // M6 disaster-curse bosses
        curse("rootmaw", 2.2f, 5.4f, com.tylermessick.jjkcraft.boss.Rootmaw::new);
        curse("tidewyrm", 2.6f, 4.4f, com.tylermessick.jjkcraft.boss.Tidewyrm::new);
        curse("cindercrown", 1.2f, 4.0f, com.tylermessick.jjkcraft.boss.Cindercrown::new);
        curse("patchwork", 1.0f, 3.0f, com.tylermessick.jjkcraft.boss.Patchwork::new);
    }

    private static void curse(String id, float w, float h) {
        curse(id, w, h, CurseEntity::new);
    }

    /** A curse with its own CurseEntity subclass (bosses). */
    private static void curse(String id, float w, float h, EntityType.EntityFactory<CurseEntity> factory) {
        TYPES.put(id, ENTITIES.register(id, () -> EntityType.Builder.<CurseEntity>of(factory, MobCategory.MONSTER)
                .sized(w, h).clientTrackingRange(10).build(JjkCraft.id(id).toString())));
    }

    public static EntityType<CurseEntity> type(String id) {
        return TYPES.get(id).get();
    }

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> TYPES.values().forEach(t -> e.put(t.get(), CurseEntity.attributes().build())));
    }
}
