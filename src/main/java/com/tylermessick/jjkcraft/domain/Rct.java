package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Tracked;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Reverse Cursed Technique (Build spec section 5, Design tab). All numbers come from rct_heal.json.
 * <ul>
 * <li>Hold H (Semi-1): heal rctHealPerTick = (Special ? 10 : 4) / 20 HP each tick while ce >= 2 * heal, 2 CE per HP.
 *     Every 20 ticks of healing adds 1 Fatigue; at 60 RCT locks for 400 ticks (then Fatigue is 0 again). Fatigue
 *     drains 1 per 40 ticks while RCT is not running; a Black Flash resets it to 0 (combat), which also ends a lock.</li>
 * <li>Tap H (Grade 1): cleanse slowness, poison, wither (and bleed / soul stacks once M4/M5 register them, see
 *     {@link #CLEANSE_HOOKS}) for 80 CE, cooldown 200 ticks.</li>
 * <li>Alt + H (Special): clear domain burnout for 100 CE, once per burnout.</li>
 * <li>Output RCT (Special): hold H while looking at an ally within output_range: heal them at 3 CE per HP. Looking at
 *     a curse instead deals positive energy damage, curse_mult (2x) the heal, through {@link #positiveEnergy}.</li>
 * </ul>
 */
public final class Rct {
    private Rct() {}

    /** Curses (M4 fills this entity type tag); positive energy deals curse_mult damage to them. */
    public static final TagKey<EntityType<?>> CURSES = TagKey.create(Registries.ENTITY_TYPE, JjkCraft.id("curses"));
    static final ResourceLocation CLEANSE_CD = JjkCraft.id("rct_cleanse");
    /** Extra cleanse steps (bleed, soul stacks) other systems add; each gets the cleansed body. */
    public static final List<Consumer<LivingEntity>> CLEANSE_HOOKS = new CopyOnWriteArrayList<>();

    static Params params(Entity e) {
        return CounterSystem.params(e, CounterSystem.RCT);
    }

    static Optional<MoveDef> move(Entity e) {
        return CounterSystem.move(e, CounterSystem.RCT);
    }

    /** HP healed per tick at this grade: rctHealPerTick = (gradeIndex == 5 ? 10 : 4) / 20. */
    public static float healPerTick(SorcererData d, @Nullable Params pr) {
        float perS = d.gradeIndex == 5 ? (pr == null ? 10f : pr.f("heal_per_s_special", 10f)) : (pr == null ? 4f : pr.f("heal_per_s", 4f));
        return perS / 20f;
    }

    public static boolean locked(SorcererData d, long now) {
        return d.rctLockUntil > now;
    }

    /** True while RCT is visibly working on {@code p} (healing itself or another): drives the tracked glow. */
    public static boolean healing(Player p) {
        CounterSystem.St st = CounterSystem.existing(p);
        return st != null && st.healingShown;
    }

    /** True while the H key is held and accepted. */
    public static boolean holding(Player p) {
        CounterSystem.St st = CounterSystem.existing(p);
        return st != null && st.rct;
    }

    // ---------------------------------------------------------------- input

    /** H held (on) or released (off). */
    public static Reject hold(ServerPlayer p, boolean on) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (!on) {
            CounterSystem.St st = CounterSystem.existing(p);
            if (st != null) stop(st, "released");
            return Reject.NONE;
        }
        Reject r = validate(p, d);
        if (r != Reject.NONE) {
            CounterSystem.refuse(p, "h", CounterSystem.RCT, r);
            return r;
        }
        CounterSystem.St st = CounterSystem.state(p);
        if (st.rct) return Reject.NONE;
        st.rct = true;
        move(p).ifPresent(m -> Moves.play(p, m.sounds().cast(), 0.8f, 1f));
        return Reject.NONE;
    }

    static Reject validate(ServerPlayer p, SorcererData d) {
        Optional<MoveDef> m = move(p);
        if (m.isEmpty()) return Reject.UNKNOWN;
        if (!p.isAlive() || p.isSpectator()) return Reject.STATE;
        if (!d.origin.hasCe()) return Reject.NOT_OWNED;
        if (d.gradeIndex < m.get().unlock().grade()) return Reject.LOCKED;
        if (locked(d, p.level().getGameTime())) return Reject.COOLDOWN;
        if (d.ce < 2 * healPerTick(d, new Params(m.get()))) return Reject.LOW_CE;
        return Reject.NONE;
    }

    /** Tap H: clears slowness, poison, wither (plus the hooks) for cleanse_ce, cooldown cleanse_cooldown_t. */
    public static Reject cleanse(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        Optional<MoveDef> m = move(p);
        if (m.isEmpty()) return Reject.UNKNOWN;
        Params pr = new Params(m.get());
        long now = p.level().getGameTime();
        Reject r = Reject.NONE;
        if (!p.isAlive() || p.isSpectator()) r = Reject.STATE;
        else if (!d.origin.hasCe()) r = Reject.NOT_OWNED;
        else if (d.gradeIndex < pr.i("cleanse_grade", 4)) r = Reject.LOCKED;
        else if (locked(d, now)) r = Reject.COOLDOWN;
        else if (d.cooldowns.getOrDefault(CLEANSE_CD, 0L) > now) r = Reject.COOLDOWN;
        else if (d.ce < pr.f("cleanse_ce", 80f)) r = Reject.LOW_CE;
        if (r != Reject.NONE) {
            CounterSystem.refuse(p, "h", CounterSystem.RCT, r);
            return r;
        }
        d.ce -= pr.f("cleanse_ce", 80f);
        d.cooldowns.put(CLEANSE_CD, now + pr.i("cleanse_cooldown_t", 200));
        int removed = 0;
        for (String id : pr.list("cleanse")) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null) continue;
            var effect = BuiltInRegistries.MOB_EFFECT.getHolder(rl);
            if (effect.isPresent() && p.removeEffect(effect.get())) removed++;
        }
        for (Consumer<LivingEntity> h : CLEANSE_HOOKS) h.accept(p);
        Moves.play(p, pr.s("sound_cleanse", m.get().sounds().impact()), 1f, 1f);
        JjkAnimations.play(p, "rct_cleanse");
        follow(p, "rct_cleanse", 26, removed);
        CeSystem.sync(p, true);
        return Reject.NONE;
    }

    /** Alt + H: clears domain burnout for burnout_clear_ce, once per burnout. */
    public static Reject clearBurnout(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        Optional<MoveDef> m = move(p);
        if (m.isEmpty()) return Reject.UNKNOWN;
        Params pr = new Params(m.get());
        long now = p.level().getGameTime();
        Reject r = Reject.NONE;
        if (!p.isAlive() || p.isSpectator()) r = Reject.STATE;
        else if (!d.origin.hasCe()) r = Reject.NOT_OWNED;
        else if (d.gradeIndex < pr.i("burnout_clear_grade", 5)) r = Reject.LOCKED;
        else if (!d.burnedOut(now)) r = Reject.STATE;
        else if (d.burnoutClearedFor == d.burnoutUntil) r = Reject.COOLDOWN;
        else if (d.ce < pr.f("burnout_clear_ce", 100f)) r = Reject.LOW_CE;
        if (r != Reject.NONE) {
            CounterSystem.refuse(p, "h", CounterSystem.RCT, r);
            return r;
        }
        d.ce -= pr.f("burnout_clear_ce", 100f);
        d.burnoutClearedFor = d.burnoutUntil;
        d.burnoutUntil = now;
        Moves.play(p, pr.s("sound_reset", m.get().sounds().impact()), 1f, 1f);
        JjkAnimations.play(p, "rct_reset");
        follow(p, "rct_reset", 32, 0);
        CeSystem.sync(p, true);
        return Reject.NONE;
    }

    // ---------------------------------------------------------------- tick

    static void tick(CounterSystem.St st, SorcererData d, long now) {
        ServerPlayer p = st.p;
        Params pr = params(p);
        if (pr == null) {
            if (st.rct) stop(st, "no data");
            return;
        }
        int max = pr.i("fatigue_max", 60);
        // a Black Flash put Fatigue back to 0 during a lock: the Zone sharpens RCT, the lock ends
        if (d.rctLockUntil > now && d.rctFatigue < max) d.rctLockUntil = now;
        // a lock that ran out leaves a rested brain
        if (d.rctLockUntil <= now && d.rctFatigue >= max) d.rctFatigue = 0;

        boolean worked = false;
        if (st.rct) {
            if (locked(d, now) || !d.origin.hasCe()) {
                stop(st, "locked");
            } else {
                worked = work(st, d, pr, now);
            }
        }
        if (worked) {
            st.rctLastUse = now;
            st.rctHealedAt = now;
            if (++st.rctUseTicks % Math.max(1, pr.i("fatigue_every_t", 20)) == 0) {
                d.rctFatigue = Math.min(max, d.rctFatigue + 1);
                if (d.rctFatigue >= max) lock(st, d, pr, now);
            }
        } else if (d.rctFatigue > 0 && d.rctFatigue < max && now - st.rctLastUse >= pr.i("fatigue_decay_t", 40)) {
            d.rctFatigue--;
            st.rctLastUse = now;
        }
        boolean show = now - st.rctHealedAt <= 4;
        if (show != st.healingShown) {
            st.healingShown = show;
            Tracked.mark(p);
        }
    }

    /** One tick of RCT: output on the looked-at ally or curse (Special), else self heal. True when it did something. */
    private static boolean work(CounterSystem.St st, SorcererData d, Params pr, long now) {
        ServerPlayer p = st.p;
        float heal = healPerTick(d, pr);
        LivingEntity target = d.gradeIndex >= pr.i("output_grade", 5) ? lookTarget(p, pr.f("output_range", 4.5f)) : null;
        if (target != null) {
            setClip(st, "rct_output");
            output(st, target);
            float perHp = pr.f("output_ce_per_hp", 3f);
            if (isCurse(target)) {
                float dmg = heal * pr.f("curse_mult", 2f);
                if (d.ce < perHp * heal) return false;
                d.ce -= perHp * heal;
                positiveEnergy(p, target, dmg);
                return true;
            }
            float missing = target.getMaxHealth() - target.getHealth();
            if (missing <= 0 || d.ce < perHp * heal) return false;
            float amount = Math.min(heal, missing);
            d.ce -= perHp * amount;
            target.heal(amount);
            return true;
        }
        output(st, null);
        setClip(st, "rct_heal");
        float missing = p.getMaxHealth() - p.getHealth();
        float perHp = pr.f("ce_per_hp", 2f);
        if (missing <= 0 || d.ce < perHp * heal) return false;
        float amount = Math.min(heal, missing);
        d.ce -= perHp * amount;
        p.heal(amount);
        if (now % 20 == 0) move(p).ifPresent(m -> Moves.play(p, m.sounds().travel(), 0.45f, 1f));
        return true;
    }

    /**
     * Positive energy against a curse: technique damage tagged positive_energy (curse_mult already applied by the
     * caller). The hook M4's curses use; it never heals a curse.
     */
    public static float positiveEnergy(LivingEntity source, LivingEntity curse, float damage) {
        MoveDef m = move(source).orElse(null);
        return Hit.strike(source, m, curse, damage, List.of(Hit.RAW, Hit.SOUL, "positive_energy"));
    }

    public static boolean isCurse(Entity e) {
        return e.getType().is(CURSES);
    }

    /** An ally (another player not on a rival team, something tamed by or allied to the healer) or a curse in reach. */
    @Nullable
    static LivingEntity lookTarget(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(range));
        AABB box = p.getBoundingBox().expandTowards(p.getLookAngle().scale(range)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, box,
                e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator() && (ally(p, le) || isCurse(le)), 0.3f);
        if (hit == null) return null;
        // nothing solid in between
        var block = p.level().clip(new net.minecraft.world.level.ClipContext(eye, hit.getLocation(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        if (block.getType() != net.minecraft.world.phys.HitResult.Type.MISS
                && block.getLocation().distanceToSqr(eye) < hit.getLocation().distanceToSqr(eye) - 0.01) return null;
        return (LivingEntity) hit.getEntity();
    }

    public static boolean ally(Player healer, LivingEntity e) {
        if (e == healer) return false;
        if (e instanceof Player op) return healer.getTeam() == null || op.getTeam() == null || healer.isAlliedTo(op);
        if (e instanceof OwnableEntity o && healer.getUUID().equals(o.getOwnerUUID())) return true;
        return e.isAlliedTo(healer);
    }

    // ---------------------------------------------------------------- state

    private static void lock(CounterSystem.St st, SorcererData d, Params pr, long now) {
        d.rctLockUntil = now + pr.i("lock_t", 400);
        ServerPlayer p = st.p;
        Moves.play(p, pr.s("sound_lock", "jjkcraft:rct_heal.lock"), 1f, 1f);
        follow(p, "rct_lock", 40, 0);
        stop(st, "fatigue lock");
        CeSystem.sync(p, true);
    }

    /** Ends a held RCT (key up, lock, death, logout, technique change). Fatigue stays. */
    static void stop(CounterSystem.St st, String why) {
        ServerPlayer p = st.p;
        boolean was = st.rct;
        st.rct = false;
        output(st, null);
        setClip(st, null);
        if (st.healingShown) {
            st.healingShown = false;
            st.rctHealedAt = Long.MIN_VALUE / 2;
            Tracked.mark(p);
        }
        if (was) move(p).ifPresent(m -> Moves.play(p, new Params(m).s("sound_off", m.sounds().cast()), 0.6f, 1f));
    }

    private static void setClip(CounterSystem.St st, @Nullable String clip) {
        if (java.util.Objects.equals(st.rctClip, clip)) return;
        if (st.rctClip != null) JjkAnimations.stop(st.p, st.rctClip);
        st.rctClip = clip;
        if (clip != null) JjkAnimations.play(st.p, clip);
    }

    /** The warm stream from the healer's hand to the ally (or curse), retargeted every tick; null removes it. */
    private static void output(CounterSystem.St st, @Nullable LivingEntity target) {
        if (target == null) {
            if (st.outputFx != null) st.outputFx.discard();
            st.outputFx = null;
            st.allyId = -1;
            return;
        }
        ServerPlayer p = st.p;
        if (st.outputFx == null || st.outputFx.isRemoved() || st.allyId != target.getId()) {
            if (st.outputFx != null) st.outputFx.discard();
            if (!(p.level() instanceof ServerLevel sl)) return;
            SpellFx fx = SpellFx.create(sl, "rct_output", "", p.position());
            fx.setLife(0).setFollow(p).setOwner(p).setStyle(isCurse(target) ? 1 : 0);
            sl.addFreshEntity(fx);
            st.outputFx = fx;
            st.allyId = target.getId();
        }
        st.outputFx.setTarget(target.position().add(0, target.getBbHeight() * 0.55, 0));
        st.outputFx.setSize(target.getBbHeight());
    }

    /** A one-shot shape that rides the player (cleanse, burnout reset, fatigue lock). */
    static void follow(ServerPlayer p, String kind, int life, int style) {
        if (!(p.level() instanceof ServerLevel sl)) return;
        SpellFx fx = SpellFx.create(sl, kind, "", p.position());
        fx.setLife(life).setFollow(p).setOwner(p).setStyle(style);
        sl.addFreshEntity(fx);
    }
}
