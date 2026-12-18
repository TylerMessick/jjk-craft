package com.tylermessick.jjkcraft.combat;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.damagesource.StunType;

/**
 * The only place that touches Epic Fight classes. Hits are read from damage events (Epic Fight attacks arrive as
 * ordinary damage on their contact phase), and this bridge plays Epic Fight's own stun animations on stagger.
 */
public final class EpicFightBridge {
    private EpicFightBridge() {}

    private static final boolean LOADED = ModList.get() != null && ModList.get().isLoaded("epicfight");

    public static boolean loaded() {
        return LOADED;
    }

    /** Plays a long stun (Epic Fight's knock-back stagger animation) for {@code seconds}. No-op without Epic Fight. */
    public static void stagger(LivingEntity target, float seconds) {
        if (!LOADED) return;
        try {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(target, LivingEntityPatch.class);
            if (patch != null) patch.applyStun(StunType.LONG, seconds);
        } catch (Throwable ignored) {
            // an entity Epic Fight does not patch simply gets the freeze-based stagger
        }
    }
}
