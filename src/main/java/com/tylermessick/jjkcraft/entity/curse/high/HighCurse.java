package com.tylermessick.jjkcraft.entity.curse.high;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.Fx;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * The shared machinery of the Grade 2, Grade 1 and Special curses: an attack state machine driven by the curse data
 * ("attacks": id, damage, reach, cooldown, anim) with each hit landing on its clip's contact frame (HighClips),
 * approach and spacing, flying movement, Special-grade phase two at half health (phase clip, burst, aura, faster and a
 * new moveset), and clean-up on death. Each curse subclass decides which attack to use and what its contact does.
 *
 * <p>State lives in {@link CurseEntity#state()}: atk (running attack id), atkT (ticks into it), cd.&lt;id&gt; (game time
 * it is ready again), phase (1 or 2), plus each curse's own keys.
 */
public abstract class HighCurse implements CurseBehavior {
    protected final String id;

    protected HighCurse(String id) {
        this.id = id;
    }

    // ------------------------------------------------------------------------------------------- hooks for subclasses

    /** Pick an attack to start now (or null to keep moving). dist = distance to the target. */
    @Nullable
    protected abstract String choose(CurseEntity e, LivingEntity target, double dist);

    /** The attack's contact frame (HighClips). */
    protected abstract void contact(CurseEntity e, String atk, @Nullable LivingEntity target);

    /** Every tick while an attack runs (t = ticks since it started). */
    protected void during(CurseEntity e, String atk, int t, @Nullable LivingEntity target) {}

    /** Every server tick, after the attack machine. */
    protected void extra(CurseEntity e, @Nullable LivingEntity target) {}

    /** True while it must not walk (rooted by its own attack, channelling, stunned...). */
    protected boolean holdStill(CurseEntity e, String atk) {
        return true;
    }

    /** How close it likes to stand to its target. */
    protected double keepAt(CurseEntity e) {
        return 1.5;
    }

    protected boolean flier() {
        return false;
    }

    /** Hover height above the target for fliers. */
    protected double hoverAbove(CurseEntity e) {
        return 4;
    }

    /** Damage taken after its own defences (armour plates, fog...). */
    protected float defend(CurseEntity e, DamageSource src, float amount) {
        return amount;
    }

    /** Phase two began (Special grade only): the moment of the burst. */
    protected void phaseBurst(CurseEntity e) {}

    /** The SpellFx style of the phase-two aura (Special grade). */
    protected int auraStyle() {
        return 0;
    }

    // ------------------------------------------------------------------------------------------- CurseBehavior

    @Override
    public void goals(CurseEntity e) {
        ensureGoals(e);
        born(e);
    }

    /** First tick of its life: phase one, the spawn sound. Also reached by a curse summoned with NBT, whose entity
     * skips applying its data (it reads the tag as a reload), so its data hp is applied here once. */
    private void born(CurseEntity e) {
        var s = e.state();
        if (s.getBoolean("born")) return;
        s.putBoolean("born", true);
        s.putInt("phase", 1);
        e.def().ifPresent(d -> {
            var hp = e.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null && hp.getBaseValue() != d.hp()) {
                hp.setBaseValue(d.hp());
                e.setHealth(d.hp());
            }
            var ar = e.getAttribute(Attributes.ARMOR);
            if (ar != null) ar.setBaseValue(d.armor());
            var sp = e.getAttribute(Attributes.MOVEMENT_SPEED);
            if (sp != null) sp.setBaseValue(d.speed());
        });
        sound(e, "spawn", 1.2f, 1f);
        HighCurses.note(id, "spawned");
    }

    /** Its own goals (also after a reload, where the entity skips goals()). */
    private void ensureGoals(CurseEntity e) {
        if (e.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof HoldGoal)) return;
        e.goalSelector.addGoal(2, new HoldGoal(e));
        if (flier()) {
            e.setNoGravity(true);
            e.goalSelector.removeAllGoals(g -> g instanceof WaterAvoidingRandomStrollGoal);
        }
    }

    @Override
    public void tick(CurseEntity e) {
        if (e.tickCount % 20 == 1) ensureGoals(e);
        born(e);
        LivingEntity target = target(e);
        var s = e.state();
        String atk = s.getString("atk");
        if (!atk.isEmpty()) {
            int t = s.getInt("atkT");
            if (target != null && faceDuring(atk)) face(e, target);
            during(e, atk, t, target);
            int ct = HighClips.contact(id, anim(e, atk), -1);
            if (t == ct) {
                if ("phase".equals(atk)) burst(e);
                else contact(e, atk, target);
                HighCurses.note(id, "attacked");
            }
            int len = Math.max(ct + 1, HighClips.length(id, anim(e, atk), 20) + extraTicks(atk));
            if (++t >= len) {
                s.remove("atk");
                s.putInt("atkT", 0);
            } else {
                s.putInt("atkT", t);
            }
        } else if (target != null && !e.isNoAi()) {
            double d = e.distanceTo(target);
            String next = choose(e, target, d);
            if (next != null && ready(e, next)) start(e, next);
        }
        atk = s.getString("atk");
        boolean still = !atk.isEmpty() && holdStill(e, atk);
        if (flier()) flyTick(e, target, still);
        else if (target != null && !still && !e.isNoAi()) approach(e, target);
        else if (still) e.getNavigation().stop();
        if (special()) specialTick(e);
        extra(e, target);
    }

    @Override
    public float hurt(CurseEntity e, DamageSource src, float amount) {
        // a kill (Float.MAX_VALUE) passes untouched: scaling it can overflow to Infinity and leave the curse at NaN health
        if (!Float.isFinite(amount) || amount > 1e9f || src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        amount = defend(e, src, amount);
        if (special() && s(e).getInt("phase") == 1 && e.getHealth() - amount <= e.getMaxHealth() * 0.5f) {
            // the turn at half health: the blow that crosses it stops at exactly half (the turn absorbs the rest),
            // then the phase clip and its burst
            e.setHealth(e.getMaxHealth() * 0.5f);
            amount = 0;
            s(e).putInt("phase", 2);
            s(e).putLong("phaseShield", e.level().getGameTime() + 34);
            force(e, "phase");
            HighCurses.note(id, "phase");
        } else if (special() && e.level().getGameTime() < s(e).getLong("phaseShield")) {
            amount *= 0.2f;
        }
        return amount;
    }

    @Override
    public void died(CurseEntity e, DamageSource src) {
        HighWorld.clear(e);
        discardFx(e);
        sound(e, "death", 1.5f, 1f);
        HighCurses.note(id, "died");
    }

    // ------------------------------------------------------------------------------------------- attack machine

    /** The data's attack, by id. */
    protected Optional<CurseDef.Attack> attack(CurseEntity e, String atk) {
        return e.def().flatMap(d -> d.attacks().stream().filter(a -> a.id().equals(atk)).findFirst());
    }

    protected String anim(CurseEntity e, String atk) {
        return attack(e, atk).map(CurseDef.Attack::anim).orElse(atk);
    }

    protected float damage(CurseEntity e, String atk) {
        return attack(e, atk).map(CurseDef.Attack::damage).orElse(4f);
    }

    protected float reach(CurseEntity e, String atk) {
        return attack(e, atk).map(CurseDef.Attack::reach).orElse(2.5f);
    }

    protected boolean ready(CurseEntity e, String atk) {
        return e.level().getGameTime() >= s(e).getLong("cd." + atk);
    }

    /** Cooldown multiplier (phase two of some Specials attacks faster). */
    protected float cooldownScale(CurseEntity e) {
        return phase2(e) ? 0.7f : 1f;
    }

    /** Extra ticks an attack holds the machine after its clip (channels that outlast their clip). */
    protected int extraTicks(String atk) {
        return 0;
    }

    protected boolean faceDuring(String atk) {
        return true;
    }

    /** Starts an attack: its clip on every client, its cooldown, its sound. */
    public void start(CurseEntity e, String atk) {
        var s = s(e);
        s.putString("atk", atk);
        s.putInt("atkT", 0);
        int cd = attack(e, atk).map(CurseDef.Attack::cooldownT).orElse(40);
        s.putLong("cd." + atk, e.level().getGameTime() + (long) (cd * cooldownScale(e)) + HighClips.length(id, anim(e, atk), 20));
        e.playAction(anim(e, atk));
        sound(e, atk, 1.4f, 0.95f + e.getRandom().nextFloat() * 0.1f);
        if (holdStill(e, atk)) e.getNavigation().stop();
    }

    /** Starts an attack now, cutting any running one (forced by the curse's own logic or the smoke scene). */
    public void force(CurseEntity e, String atk) {
        s(e).remove("atk");
        s(e).remove("cd." + atk);
        start(e, atk);
    }

    protected boolean attacking(CurseEntity e) {
        return !s(e).getString("atk").isEmpty();
    }

    protected String current(CurseEntity e) {
        return s(e).getString("atk");
    }

    // ------------------------------------------------------------------------------------------- movement

    protected void approach(CurseEntity e, LivingEntity target) {
        double d = e.distanceTo(target);
        if (d > keepAt(e) + 0.5) {
            if (e.tickCount % 10 == 0 || e.getNavigation().isDone()) e.getNavigation().moveTo(target, d > 8 ? 1.25 : 1.0);
        } else {
            e.getNavigation().stop();
            face(e, target);
        }
    }

    private void flyTick(CurseEntity e, @Nullable LivingEntity target, boolean still) {
        e.setNoGravity(true);
        e.fallDistance = 0;
        if (still) {
            e.setDeltaMovement(e.getDeltaMovement().scale(0.7));
            return;
        }
        Vec3 goal;
        if (target != null) {
            // circle the target at a hover height, a slow orbit so it is never a sitting duck
            double ang = (e.tickCount * 0.02 + e.getId()) % (Math.PI * 2);
            double r = keepAt(e);
            goal = target.position().add(Math.cos(ang) * r, hoverAbove(e), Math.sin(ang) * r);
            face(e, target);
        } else {
            double ang = (e.tickCount * 0.01 + e.getId()) % (Math.PI * 2);
            Vec3 home = Fx.surface(e.level(), e.position());
            goal = new Vec3(e.getX() + Math.cos(ang) * 2, home.y + 3, e.getZ() + Math.sin(ang) * 2);
        }
        Vec3 to = goal.subtract(e.position());
        double spd = e.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1.6;
        Vec3 v = to.lengthSqr() > 0.01 ? to.normalize().scale(Math.min(spd, to.length() * 0.2)) : Vec3.ZERO;
        e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(v.scale(0.4)));
        if (target == null && v.horizontalDistanceSqr() > 1e-4) {
            float yaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90f;
            e.setYRot(yaw);
            e.yBodyRot = yaw;
            e.yHeadRot = yaw;
        }
    }

    /** Turns body and head to face a target. */
    protected static void face(CurseEntity e, Entity t) {
        double dx = t.getX() - e.getX(), dz = t.getZ() - e.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        e.setYRot(yaw);
        e.yBodyRot = yaw;
        e.yHeadRot = yaw;
        e.yRotO = yaw;
        e.yBodyRotO = yaw;
    }

    // ------------------------------------------------------------------------------------------- Special grade

    protected boolean special() {
        return false;
    }

    public boolean phase2(CurseEntity e) {
        return s(e).getInt("phase") == 2;
    }

    private static final ResourceLocation PHASE_SPEED = JjkCraft.id("curse_phase_two");

    private void specialTick(CurseEntity e) {
        if (!phase2(e)) return;
        var sp = e.getAttribute(Attributes.MOVEMENT_SPEED);
        if (sp != null && sp.getModifier(PHASE_SPEED) == null) {
            sp.addTransientModifier(new AttributeModifier(PHASE_SPEED, 0.35, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        // the phase-two aura follows the body for as long as it lives (re-made after a reload)
        int auraId = s(e).getInt("aura");
        Entity aura = auraId > 0 ? e.level().getEntity(auraId) : null;
        if ((aura == null || aura.isRemoved()) && e.level().getGameTime() >= s(e).getLong("phaseShield") - 20) {
            SpellFx a = fx(e, "ch_aura", e.position(), e.getBbWidth(), 0).setFollow(e).setStyle(auraStyle()).setLen(e.getBbHeight());
            add(e, a);
            s(e).putInt("aura", a.getId());
        }
    }

    /** Called from the phase clip's contact by subclasses' contact(): the burst every Special shares. */
    protected void burst(CurseEntity e) {
        add(e, fx(e, "ch_phase", e.position(), e.getBbWidth() * 1.4f, 40).setStyle(auraStyle()).setLen(e.getBbHeight()));
        for (LivingEntity le : Fx.around(e.level(), e.position(), 6, e)) {
            if (le instanceof CurseEntity) continue;
            Fx.knock(le, le.position().subtract(e.position()).add(0, 0.5, 0), 1.4);
            le.hurt(e.damageSources().mobAttack(e), 6);
        }
        sound(e, "burst", 2.5f, 0.9f);
        phaseBurst(e);
    }

    // ------------------------------------------------------------------------------------------- helpers

    protected static net.minecraft.nbt.CompoundTag s(CurseEntity e) {
        return e.state();
    }

    @Nullable
    protected static LivingEntity target(CurseEntity e) {
        LivingEntity t = e.getTarget();
        if (t == null || !t.isAlive() || (t instanceof Player p && (p.isCreative() || p.isSpectator()))) return null;
        return t;
    }

    /** Damage from this curse (a mob attack) to one entity. */
    protected static boolean hit(CurseEntity e, LivingEntity t, float dmg) {
        return t.hurt(e.damageSources().mobAttack(e), dmg);
    }

    /** Melee on the contact frame: hits the target if it is still within reach (a little grace for latency). */
    protected boolean melee(CurseEntity e, @Nullable LivingEntity t, String atk, double knock) {
        if (t == null) return false;
        double r = reach(e, atk) + 0.6 + t.getBbWidth() / 2;
        if (e.distanceTo(t) > r) return false;
        boolean ok = hit(e, t, damage(e, atk));
        if (ok && knock > 0) Fx.knock(t, t.position().subtract(e.position()), knock);
        return ok;
    }

    /** Living things (not curses) within r of p. */
    protected static List<LivingEntity> victims(CurseEntity e, Vec3 p, double r) {
        return Fx.only(Fx.around(e.level(), p, r, e), x -> !(x instanceof CurseEntity) && !(x instanceof Player pl && (pl.isCreative() || pl.isSpectator())));
    }

    protected static SpellFx fx(CurseEntity e, String kind, Vec3 at, float size, int life) {
        SpellFx f = SpellFx.create((ServerLevel) e.level(), kind, "curse:" + e.curseId(), at);
        f.setSize(size).setLife(life).setOwner(e);
        return f;
    }

    protected static SpellFx add(CurseEntity e, SpellFx f) {
        e.level().addFreshEntity(f);
        return f;
    }

    /** Discards every shape this curse owns (death: pools, fog, veils and auras go with it). */
    protected static void discardFx(CurseEntity e) {
        for (SpellFx f : e.level().getEntitiesOfClass(SpellFx.class, e.getBoundingBox().inflate(64), f -> f.ownerId() == e.getId())) {
            f.discard();
        }
    }

    protected static Vec3 eye(CurseEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.8, 0);
    }

    protected static Vec3 flatDir(Entity from, Entity to) {
        Vec3 d = to.position().subtract(from.position());
        d = new Vec3(d.x, 0, d.z);
        return d.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, from.getYRot()) : d.normalize();
    }

    protected static boolean effect(LivingEntity t, Holder<MobEffect> eff, int ticks, int amp) {
        Fx.effect(t, eff, ticks, amp);
        return true;
    }

    /** Plays jjkcraft:curse.&lt;id&gt;.&lt;key&gt; at the curse (procedural sounds, tools/sound/gen_curses_high.py). */
    protected void sound(CurseEntity e, String key, float vol, float pitch) {
        SoundEvent ev = SoundEvent.createVariableRangeEvent(JjkCraft.id("curse." + id + "." + key));
        e.level().playSound(null, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), ev, SoundSource.HOSTILE, vol, pitch);
    }

    protected static void soundAt(CurseEntity e, String curse, String key, Vec3 p, float vol) {
        SoundEvent ev = SoundEvent.createVariableRangeEvent(JjkCraft.id("curse." + curse + "." + key));
        e.level().playSound(null, p.x, p.y, p.z, ev, SoundSource.HOSTILE, vol, 1f);
    }

    /** Keeps the curse's own wander goal from running while it has a target or is mid-attack. */
    static final class HoldGoal extends Goal {
        private final CurseEntity e;

        HoldGoal(CurseEntity e) {
            this.e = e;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return target(e) != null || !e.state().getString("atk").isEmpty();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }
    }
}
