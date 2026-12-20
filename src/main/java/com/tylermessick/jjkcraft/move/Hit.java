package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.combat.BlackFlash;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Every technique hit goes through {@link #strike} (Build spec section 7). Damage passes through the section 3 formula
 * {@code outgoingDamage = damage * output * vowMult * (inZone ? 1.25 : 1) * pvpMult}, then the registered
 * {@link Blocker}s (Infinity, Amplification, ...) get a say, then it lands as a {@link TechniqueDamageSource} that
 * carries the move id and tags so damage-event listeners can read them.
 *
 * <p>Tags (the move's own tags are always added): {@link #SOUL} soul damage, ignores armor; {@link #IGNORES_INFINITY};
 * {@link #MELEE} a body hit that can open a Black Flash window when the caster is reinforcing; {@link #PROJECTILE};
 * {@link #SURE_HIT}; {@link #RAW} skip the output formula (already scaled).
 */
public final class Hit {
    private Hit() {}

    public static final String SOUL = "soul", IGNORES_INFINITY = "ignores_infinity", MELEE = "melee", PROJECTILE = "projectile",
            SURE_HIT = "sure_hit", BLACK_FLASH = "black_flash", RAW = "raw";

    public static final ResourceKey<DamageType> TECHNIQUE = ResourceKey.create(Registries.DAMAGE_TYPE, JjkCraft.id("technique"));
    public static final ResourceKey<DamageType> TECHNIQUE_SOUL = ResourceKey.create(Registries.DAMAGE_TYPE, JjkCraft.id("technique_soul"));

    /** Ticks after a respawn during which a player takes no technique damage from players (Build spec section 9). */
    public static final int RESPAWN_PROTECTION_T = 200;

    /** One technique hit, as blockers see it. {@code damage} is after the output formula. */
    public record Info(@Nullable LivingEntity attacker, LivingEntity target, @Nullable MoveDef move, float damage, Set<String> tags) {
        public boolean has(String tag) {
            return tags.contains(tag);
        }
    }

    /** Can cancel a hit (return true), e.g. Infinity stopping a hit that has no bypass tag. */
    @FunctionalInterface
    public interface Blocker {
        boolean blocks(Info hit);
    }

    /** M5 binding vows: the vowMult of the output formula for one hit (1 = no vow). */
    @FunctionalInterface
    public interface VowMult {
        float mult(@Nullable LivingEntity attacker, @Nullable MoveDef move, LivingEntity target);
    }

    public static VowMult VOW_MULT = (a, m, t) -> 1f;

    private static final List<Blocker> BLOCKERS = new CopyOnWriteArrayList<>();

    public static void addBlocker(Blocker b) {
        BLOCKERS.add(b);
    }

    /** The damage source every technique hit uses; listeners can read the move and tags. */
    public static final class TechniqueDamageSource extends DamageSource {
        public final @Nullable MoveDef move;
        public final Set<String> tags;

        TechniqueDamageSource(Holder<DamageType> type, @Nullable Entity direct, @Nullable Entity cause, @Nullable MoveDef move, Set<String> tags) {
            super(type, direct, cause);
            this.move = move;
            this.tags = tags;
        }
    }

    /** Tags of a damage source if it is a technique hit, else empty. */
    public static Set<String> tags(DamageSource src) {
        return src instanceof TechniqueDamageSource t ? t.tags : Set.of();
    }

    /** From an executor: the hit belongs to the cast in {@code ctx}. Returns the health the target actually lost. */
    public static float strike(Ctx ctx, Entity target, float damage, String... tags) {
        return strike(ctx.caster(), ctx.move(), target, damage, Arrays.asList(tags), ctx.inCinematic());
    }

    /** Hit.strike(source, target, damage, tags). Returns the health the target actually lost (0 if blocked). */
    public static float strike(@Nullable LivingEntity attacker, @Nullable MoveDef move, Entity target, float damage, Collection<String> tags) {
        return strike(attacker, move, target, damage, tags, false);
    }

    static float strike(@Nullable LivingEntity attacker, @Nullable MoveDef move, Entity target, float damage, Collection<String> extra,
                        boolean cinematic) {
        if (!(target instanceof LivingEntity living) || !living.isAlive() || target.level().isClientSide) return 0f;
        if (target == attacker) return 0f;
        Set<String> tags = new HashSet<>(extra);
        if (move != null) tags.addAll(move.tags());
        float dmg = tags.contains(RAW) ? damage : scaled(attacker, move, living, damage);
        if (dmg <= 0) return 0f;
        Info info = new Info(attacker, living, move, dmg, Set.copyOf(tags));
        for (Blocker b : BLOCKERS) if (b.blocks(info)) return 0f;
        var types = target.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Holder<DamageType> type = types.getHolderOrThrow(tags.contains(SOUL) ? TECHNIQUE_SOUL : TECHNIQUE);
        DamageSource src = new TechniqueDamageSource(type, attacker, attacker, move, info.tags());
        float before = living.getHealth() + living.getAbsorptionAmount();
        living.invulnerableTime = 0; // technique hits are timed by their executors, not vanilla i-frames
        boolean prev = CinematicLock.applying;
        if (cinematic) CinematicLock.applying = true;
        try {
            living.hurt(src, dmg);
        } finally {
            CinematicLock.applying = prev;
        }
        float dealt = Math.max(0f, before - (living.getHealth() + living.getAbsorptionAmount()));
        if (dealt > 0 && tags.contains(MELEE) && attacker instanceof ServerPlayer sp) {
            BlackFlash.onContact(sp, living, dealt, sp.level().getGameTime());
        }
        return dealt;
    }

    /** The section 3 output formula for one hit (no blockers, no armor). */
    public static float scaled(@Nullable LivingEntity attacker, @Nullable MoveDef move, LivingEntity target, float damage) {
        float output = 1f;
        boolean zone = false;
        if (attacker instanceof Player p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            if (d.origin.hasCe()) output = GameData.grade(d.gradeIndex).output();
            zone = d.inZone(p.level().getGameTime());
        }
        float pvp = pvpMult(attacker, target, move);
        if (pvp <= 0) return 0f;
        return CeMath.outgoingDamage(damage, output, VOW_MULT.mult(attacker, move, target), zone, pvp);
    }

    /**
     * pvpMult(source, target) = 1 unless both are players. Then the move's pvp.damage_mult if its file sets one,
     * else the server config (pvp_shrine_mult for Shrine, pvp_technique_mult otherwise). 0 during respawn protection.
     */
    public static float pvpMult(@Nullable LivingEntity attacker, LivingEntity target, @Nullable MoveDef move) {
        if (!(attacker instanceof Player) || !(target instanceof Player tp)) return 1f;
        if (tp.tickCount < RESPAWN_PROTECTION_T) return 0f;
        if (move != null && move.pvp().isPresent()) return move.pvp().get().damageMult();
        boolean loaded = JjkConfig.SERVER_SPEC.isLoaded();
        if (move != null && "shrine".equals(move.technique())) return loaded ? JjkConfig.PVP_SHRINE_MULT.get().floatValue() : 0.5f;
        return loaded ? JjkConfig.PVP_TECHNIQUE_MULT.get().floatValue() : 0.6f;
    }
}
