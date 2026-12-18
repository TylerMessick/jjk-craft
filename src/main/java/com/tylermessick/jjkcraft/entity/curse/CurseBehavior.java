package com.tylermessick.jjkcraft.entity.curse;

import net.minecraft.world.damagesource.DamageSource;

/**
 * A curse's behaviour, chosen by its data's "ai". One shared instance per ai name: keep per-curse state on the entity
 * ({@link CurseEntity#state()}), never in fields. Owners register theirs in their own init class.
 */
public interface CurseBehavior {
    /** Add goals (server side, once, after the curse's data is known). */
    default void goals(CurseEntity e) {}

    /** Every server tick. */
    default void tick(CurseEntity e) {}

    /** Before damage applies. Return the damage to take (0 cancels). */
    default float hurt(CurseEntity e, DamageSource src, float amount) { return amount; }

    /** On death, before drops. */
    default void died(CurseEntity e, DamageSource src) {}
}
