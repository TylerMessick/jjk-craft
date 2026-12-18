package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Tracked;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.net.S2CCastRejected;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Simple Domain and Domain Amplification (Build spec section 5, Design tab "Counters"), plus the per-player state
 * {@link Rct} runs on. Both are toggles that are not technique moves: they live outside the cast pipeline (which only
 * knows the Z-B slots) but block technique casts there (CastPipeline.validate checks the two flags).
 *
 * <p><b>Simple Domain</b> (N, grade >= technique.simple_domain_grade): drains 8 CE/s, caps movement at 0.05 b/t (no
 * sprint, no jump), ends at 0 CE or on a second press. Sure-hit does not apply to its user ({@link Counters}). The field
 * (a 2-block circle at the feet) also does what it does in the show, where anything that enters it is met by a reflex
 * draw: projectiles crossing into it are struck away at its edge, melee from inside it is half cut and answered with a
 * counter-strike, technique projectiles that land are half cut. Each such reaction costs react_ce and the same attacker
 * is answered at most once per react_cooldown_t.
 *
 * <p><b>Domain Amplification</b> (Left Alt + N, Grade 1): drains 12 CE/s, the user's own technique is off, and any
 * technique effect touching the user is nullified on them: technique hits (Hit blocker), sure-hit, technique fields
 * and pushes (Fx guards and Blue's field skip them), Infinity (InfinitySystem lets an amplified attacker through).
 *
 * <p>The two are exclusive: switching one on switches the other off. Both switch off any running technique toggle
 * (Infinity, Shadow Travel). Everything stops on death, logout and technique change.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class CounterSystem {
    private CounterSystem() {}

    public static final String SIMPLE_DOMAIN = "simple_domain", AMPLIFICATION = "domain_amplification", RCT = "rct_heal";
    /** Ground speed in blocks per tick for each unit of the movement speed attribute (vanilla walk: 0.1 -> 4.317 m/s). */
    public static final double BPT_PER_SPEED = 2.1585;
    static final ResourceLocation SD_SPEED = JjkCraft.id("simple_domain_speed");
    static final ResourceLocation SD_JUMP = JjkCraft.id("simple_domain_jump");
    static final String DEFLECTED = "jjkcraft.sd_deflected";

    /** Per-player counter state; an entry lives while anything is on, RCT fatigue is above 0, or RCT is locked. */
    static final class St {
        ServerPlayer p;
        boolean sd, amp, rct;
        @Nullable ResourceLocation technique;
        boolean seenTechnique;
        double sdSpeedMod = Double.NaN;
        final Map<UUID, Long> reactReady = new HashMap<>();
        // RCT
        int rctUseTicks;
        long rctLastUse = Long.MIN_VALUE / 2;
        long rctHealedAt = Long.MIN_VALUE / 2;
        boolean healingShown;
        @Nullable String rctClip;
        @Nullable SpellFx outputFx;
        int allyId = -1;

        St(ServerPlayer p) {
            this.p = p;
        }
    }

    static final Map<UUID, St> STATES = new HashMap<>();
    private static boolean reacting;

    static St state(ServerPlayer p) {
        St st = STATES.computeIfAbsent(p.getUUID(), k -> new St(p));
        st.p = p;
        return st;
    }

    @Nullable
    static St existing(Entity e) {
        St st = STATES.get(e.getUUID());
        return st != null && st.p == e ? st : null;
    }

    // ---------------------------------------------------------------- data

    public static Optional<MoveDef> move(Entity e, String id) {
        return Moves.get(e.registryAccess(), id);
    }

    static Params params(Entity e, String id) {
        return move(e, id).map(Params::new).orElse(null);
    }

    /** Grade index Simple Domain unlocks at for this sorcerer: technique.simple_domain_grade, else the move's unlock. */
    public static int simpleDomainGrade(Player p, SorcererData d) {
        if (d.technique != null) {
            var t = JjkRegistries.technique(p.registryAccess(), d.technique);
            if (t.isPresent()) return t.get().simpleDomainGrade();
        }
        return move(p, SIMPLE_DOMAIN).map(m -> m.unlock().grade()).orElse(1);
    }

    static void refuse(ServerPlayer p, String slot, String moveId, Reject r) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new S2CCastRejected(slot, moveId, r.ordinal()));
    }

    // ---------------------------------------------------------------- Simple Domain

    /** The N key: switches Simple Domain on (validated) or off. Returns NONE when the switch went through. */
    public static Reject toggleSimpleDomain(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.simpleDomainOn) {
            setSimpleDomain(p, false, "toggled");
            return Reject.NONE;
        }
        Reject r = validateSimpleDomain(p, d);
        if (r != Reject.NONE) {
            refuse(p, "n", SIMPLE_DOMAIN, r);
            return r;
        }
        setSimpleDomain(p, true, "toggled");
        return Reject.NONE;
    }

    public static Reject validateSimpleDomain(ServerPlayer p, SorcererData d) {
        Optional<MoveDef> m = move(p, SIMPLE_DOMAIN);
        if (m.isEmpty()) return Reject.UNKNOWN;
        if (!p.isAlive() || p.isSpectator()) return Reject.STATE;
        if (!d.origin.hasCe()) return Reject.NOT_OWNED;
        if (d.gradeIndex < simpleDomainGrade(p, d)) return Reject.LOCKED;
        if (Freeze.isLocked(p) || CinematicLock.isActive(p)) return Reject.CINEMATIC;
        if (d.ce < m.get().cost().cePerS() / 20f || d.ce <= 0) return Reject.LOW_CE;
        return Reject.NONE;
    }

    public static void setSimpleDomain(ServerPlayer p, boolean on, String why) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.simpleDomainOn == on && (!on || STATES.containsKey(p.getUUID()))) return;
        St st = state(p);
        if (on) {
            if (d.amplificationOn) setAmplification(p, false, "switched");
            stopTechniqueToggles(p);
        }
        d.simpleDomainOn = on;
        st.sd = on;
        speedCap(p, st, on);
        Optional<MoveDef> m = move(p, SIMPLE_DOMAIN);
        if (on) {
            m.ifPresent(x -> Moves.play(p, x.sounds().cast(), 0.9f, 1f));
            JjkAnimations.play(p, "simple_domain_stance");
            p.setSprinting(false);
        } else {
            m.ifPresent(x -> Moves.play(p, new Params(x).s("sound_off", x.sounds().cast()), 0.8f, 1f));
            JjkAnimations.stop(p, "simple_domain_stance");
            st.reactReady.clear();
        }
        JjkCraft.LOG.debug("simple domain {} for {} ({})", on, p.getName().getString(), why);
        Tracked.mark(p);
        CeSystem.sync(p, true);
    }

    /** Movement cap: the speed attribute is scaled so the ground speed is at most speed_cap b/t; no jumping. */
    static void speedCap(ServerPlayer p, St st, boolean on) {
        AttributeInstance s = p.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance j = p.getAttribute(Attributes.JUMP_STRENGTH);
        if (!on) {
            if (s != null) s.removeModifier(SD_SPEED);
            if (j != null) j.removeModifier(SD_JUMP);
            st.sdSpeedMod = Double.NaN;
            return;
        }
        Params pr = params(p, SIMPLE_DOMAIN);
        double cap = (pr == null ? 0.05 : pr.f("speed_cap", 0.05f)) / BPT_PER_SPEED;
        if (s != null) {
            AttributeModifier old = s.getModifier(SD_SPEED);
            double base = s.getValue();
            if (old != null) base = base / (1 + old.amount());
            double amount = base > cap ? cap / base - 1 : 0;
            if (Double.isNaN(st.sdSpeedMod) || Math.abs(amount - st.sdSpeedMod) > 1e-3) {
                s.removeModifier(SD_SPEED);
                if (amount < 0) s.addTransientModifier(new AttributeModifier(SD_SPEED, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                st.sdSpeedMod = amount;
            }
        }
        if (j != null && j.getModifier(SD_JUMP) == null)
            j.addTransientModifier(new AttributeModifier(SD_JUMP, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** Ground speed cap in blocks per tick the movement attribute now allows (tests). */
    public static double groundSpeed(Player p) {
        return p.getAttributeValue(Attributes.MOVEMENT_SPEED) * BPT_PER_SPEED * (p.isSprinting() ? 1.3 : 1.0);
    }

    // ---------------------------------------------------------------- Domain Amplification

    public static Reject toggleAmplification(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.amplificationOn) {
            setAmplification(p, false, "toggled");
            return Reject.NONE;
        }
        Reject r = validateAmplification(p, d);
        if (r != Reject.NONE) {
            refuse(p, "n", AMPLIFICATION, r);
            return r;
        }
        setAmplification(p, true, "toggled");
        return Reject.NONE;
    }

    public static Reject validateAmplification(ServerPlayer p, SorcererData d) {
        Optional<MoveDef> m = move(p, AMPLIFICATION);
        if (m.isEmpty()) return Reject.UNKNOWN;
        if (!p.isAlive() || p.isSpectator()) return Reject.STATE;
        if (!d.origin.hasCe()) return Reject.NOT_OWNED;
        if (d.gradeIndex < m.get().unlock().grade()) return Reject.LOCKED;
        if (Freeze.isLocked(p) || CinematicLock.isActive(p)) return Reject.CINEMATIC;
        if (d.ce < m.get().cost().cePerS() / 20f || d.ce <= 0) return Reject.LOW_CE;
        return Reject.NONE;
    }

    public static void setAmplification(ServerPlayer p, boolean on, String why) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.amplificationOn == on && (!on || STATES.containsKey(p.getUUID()))) return;
        St st = state(p);
        if (on) {
            if (d.simpleDomainOn) setSimpleDomain(p, false, "switched");
            stopTechniqueToggles(p);
        }
        d.amplificationOn = on;
        st.amp = on;
        Optional<MoveDef> m = move(p, AMPLIFICATION);
        if (on) {
            m.ifPresent(x -> Moves.play(p, x.sounds().cast(), 0.9f, 1f));
            JjkAnimations.play(p, "amplification_stance");
        } else {
            m.ifPresent(x -> Moves.play(p, new Params(x).s("sound_off", x.sounds().cast()), 0.8f, 1f));
            JjkAnimations.stop(p, "amplification_stance");
        }
        JjkCraft.LOG.debug("amplification {} for {} ({})", on, p.getName().getString(), why);
        Tracked.mark(p);
        CeSystem.sync(p, true);
    }

    /** Switches off the player's running technique toggles (Infinity, Shadow Travel): their technique is now off. */
    static void stopTechniqueToggles(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        for (String slot : Moves.SLOTS) {
            for (boolean hold : new boolean[]{false, true}) {
                Optional<MoveDef> m = Moves.inSlot(p.registryAccess(), d, slot, hold);
                if (m.isPresent() && m.get().isToggle() && CastPipeline.toggleOn(p, m.get().id())) {
                    CastPipeline.press(p, slot, hold, p.getLookAngle(), -1);
                }
            }
        }
    }

    /** Switches every counter off (death, logout, technique change, domain cleanup, tests). */
    public static void stopAll(ServerPlayer p, String why) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        St st = STATES.get(p.getUUID());
        if (d.simpleDomainOn || (st != null && st.sd)) setSimpleDomain(p, false, why);
        if (d.amplificationOn || (st != null && st.amp)) setAmplification(p, false, why);
        if (st != null) Rct.stop(st, why);
        // a stale flag (no entry) still has its modifiers removed
        speedCap(p, st != null ? st : new St(p), false);
        d.simpleDomainOn = false;
        d.amplificationOn = false;
    }

    // ---------------------------------------------------------------- tick

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post e) {
        if (STATES.isEmpty()) return;
        for (St st : new ArrayList<>(STATES.values())) {
            ServerPlayer p = st.p;
            try {
                tick(st, p.level().getGameTime());
            } catch (Throwable t) {
                JjkCraft.LOG.error("counter tick failed for {}", p.getName().getString(), t);
            }
        }
        Iterator<Map.Entry<UUID, St>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            St st = it.next().getValue();
            SorcererData d = st.p.getData(ModAttachments.SORCERER);
            long now = st.p.level().getGameTime();
            boolean idle = !st.sd && !st.amp && !st.rct && d.rctFatigue <= 0 && d.rctLockUntil <= now && st.outputFx == null;
            if (idle || st.p.isRemoved() && !st.p.isAlive()) it.remove();
        }
    }

    /** One server tick of every counter of {@code st.p} at game time {@code now}. */
    static void tick(St st, long now) {
        ServerPlayer p = st.p;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        // technique change: everything stops (CastPipeline does the same for technique toggles)
        if (!st.seenTechnique) {
            st.seenTechnique = true;
            st.technique = d.technique;
        } else if (!Objects.equals(st.technique, d.technique)) {
            st.technique = d.technique;
            stopAll(p, "technique changed");
        }
        if (!p.isAlive()) {
            stopAll(p, "dead");
            return;
        }
        if (st.sd) tickSimpleDomain(st, d, now);
        if (st.amp) tickAmplification(st, d);
        Rct.tick(st, d, now);
    }

    private static void tickSimpleDomain(St st, SorcererData d, long now) {
        ServerPlayer p = st.p;
        Optional<MoveDef> m = move(p, SIMPLE_DOMAIN);
        float drain = m.map(x -> x.cost().cePerS()).orElse(8f) / 20f;
        if (m.isEmpty() || !d.origin.hasCe() || d.ce < drain || !d.simpleDomainOn) {
            setSimpleDomain(p, false, d.ce < drain ? "out of CE" : "stopped");
            return;
        }
        d.ce -= drain;
        if (p.isSprinting()) p.setSprinting(false);
        if (now % 10 == 0) speedCap(p, st, true);
        if (now % 40 == 0) Moves.play(p, m.get().sounds().travel(), 0.35f, 1f);
        deflectProjectiles(st, d, new Params(m.get()), now);
    }

    private static void tickAmplification(St st, SorcererData d) {
        ServerPlayer p = st.p;
        Optional<MoveDef> m = move(p, AMPLIFICATION);
        float drain = m.map(x -> x.cost().cePerS()).orElse(12f) / 20f;
        if (m.isEmpty() || !d.origin.hasCe() || d.ce < drain || !d.amplificationOn) {
            setAmplification(p, false, d.ce < drain ? "out of CE" : "stopped");
            return;
        }
        d.ce -= drain;
        if (p.level().getGameTime() % 40 == 20) Moves.play(p, m.get().sounds().travel(), 0.3f, 1f);
    }

    // ---------------------------------------------------------------- Simple Domain reflex

    /** True if {@code pos} lies in the field of a Simple Domain user standing at {@code feet}. */
    public static boolean inField(Vec3 feet, double radius, Vec3 pos) {
        double dx = pos.x - feet.x, dz = pos.z - feet.z;
        return dx * dx + dz * dz <= radius * radius && pos.y >= feet.y - 0.6 && pos.y <= feet.y + 2.6;
    }

    /** Pays for one reaction against {@code attacker}; false when the pool is short or that attacker was just answered. */
    static boolean react(St st, SorcererData d, Params pr, @Nullable Entity attacker, long now) {
        float ce = pr.f("react_ce", 5f);
        if (d.ce < ce) return false;
        if (attacker != null) {
            Long ready = st.reactReady.get(attacker.getUUID());
            if (ready != null && ready > now) return false;
            st.reactReady.put(attacker.getUUID(), now + pr.i("react_cooldown_t", 8));
        }
        d.ce -= ce;
        return true;
    }

    private static void deflectProjectiles(St st, SorcererData d, Params pr, long now) {
        ServerPlayer p = st.p;
        double r = pr.f("radius", 2f);
        Vec3 feet = p.position();
        AABB box = p.getBoundingBox().inflate(r + 4);
        for (Projectile pj : p.level().getEntitiesOfClass(Projectile.class, box)) {
            if (pj.getOwner() == p || pj.getTags().contains(DEFLECTED) || !pj.isAlive()) continue;
            Vec3 v = pj.getDeltaMovement();
            if (v.lengthSqr() < 0.01) continue;
            Vec3 pos = pj.position(), next = pos.add(v);
            if (!inField(feet, r + 0.2, next) && !inField(feet, r + 0.2, pos)) continue;
            Vec3 center = feet.add(0, 1.0, 0);
            Vec3 n = new Vec3(pos.x - center.x, 0, pos.z - center.z);
            n = n.lengthSqr() < 1e-6 ? v.scale(-1).normalize() : n.normalize();
            if (!react(st, d, pr, pj.getOwner(), now)) continue;
            // struck away at the edge: reflect off the field's wall, lose most of the speed, pop up a little
            Vec3 refl = v.subtract(n.scale(2 * v.dot(n)));
            Vec3 out = refl.scale(0.45).add(n.scale(0.25)).add(0, 0.18, 0);
            Vec3 edge = new Vec3(feet.x + n.x * (r + 0.15), Math.max(pos.y, feet.y + 0.3), feet.z + n.z * (r + 0.15));
            pj.setPos(edge);
            pj.setDeltaMovement(out);
            pj.hurtMarked = true;
            pj.addTag(DEFLECTED);
            reactFx(p, edge, n, 0);
        }
    }

    /** A reaction at {@code at} on the field's edge, facing out along {@code n}; style 0 = deflect, 1 = cut, 2 = counter. */
    static void reactFx(ServerPlayer p, Vec3 at, Vec3 n, int style) {
        if (!(p.level() instanceof ServerLevel sl)) return;
        SpellFx fx = SpellFx.create(sl, "sd_react", "", at);
        fx.setLife(14).setStyle(style).setSize(1f).setOwner(p);
        fx.setDir(new Vec3(n.x, 0, n.z).lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : new Vec3(n.x, 0, n.z));
        fx.setTarget(p.position());
        sl.addFreshEntity(fx);
        move(p, SIMPLE_DOMAIN).ifPresent(m -> Moves.play(p.level(), at, m.sounds().impact(), 0.9f, 0.9f + 0.2f * p.getRandom().nextFloat()));
    }

    /** Melee from inside the field and technique projectiles that land are cut; melee is answered by a counter-strike. */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onIncoming(LivingIncomingDamageEvent e) {
        if (reacting || !(e.getEntity() instanceof ServerPlayer p) || e.getAmount() <= 0) return;
        St st = existing(p);
        if (st == null || !st.sd) return;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        Params pr = params(p, SIMPLE_DOMAIN);
        if (pr == null) return;
        DamageSource src = e.getSource();
        Entity cause = src.getEntity(), direct = src.getDirectEntity();
        long now = p.level().getGameTime();
        double r = pr.f("radius", 2f);
        boolean technique = src instanceof Hit.TechniqueDamageSource;
        boolean projectile = direct instanceof Projectile || Hit.tags(src).contains(Hit.PROJECTILE);
        if (technique && !projectile) return; // fields, beams, sure-hit: the circle only answers what enters it
        Vec3 from = direct != null ? direct.position() : cause != null ? cause.position() : null;
        if (from == null) return;
        Vec3 n = new Vec3(from.x - p.getX(), 0, from.z - p.getZ());
        n = n.lengthSqr() < 1e-6 ? p.getLookAngle().multiply(1, 0, 1).normalize() : n.normalize();
        Vec3 edge = p.position().add(n.scale(r * 0.9)).add(0, 1.0, 0);
        if (projectile) {
            if (!react(st, d, pr, cause != null ? cause : direct, now)) return;
            e.setAmount(e.getAmount() * (1 - pr.f("projectile_cut", 0.5f)));
            reactFx(p, edge, n, 1);
            return;
        }
        // melee: the attacker stands in the circle
        if (!(cause instanceof LivingEntity attacker) || direct != cause || !inField(p.position(), r + 0.6, attacker.position())) return;
        if (!react(st, d, pr, attacker, now)) return;
        e.setAmount(e.getAmount() * (1 - pr.f("melee_cut", 0.5f)));
        reactFx(p, edge, n, 2);
        reacting = true;
        try {
            attacker.hurt(p.damageSources().playerAttack(p), pr.f("counter_damage", 3f));
            double k = pr.f("counter_knock", 0.9f) * Math.max(0, 1 - attacker.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            attacker.setDeltaMovement(attacker.getDeltaMovement().add(n.x * k, 0.25 * Math.min(1, k), n.z * k));
            attacker.hurtMarked = true;
        } finally {
            reacting = false;
        }
    }

    // ---------------------------------------------------------------- cleanup

    @SubscribeEvent
    static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) stopAll(p, "death");
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            stopAll(p, "logout");
            STATES.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        // flags saved on (a crash, an old save) never come back on by themselves
        if (d.simpleDomainOn || d.amplificationOn) stopAll(p, "login");
        long now = p.level().getGameTime();
        if (d.rctFatigue > 0 || d.rctLockUntil > now) state(p);
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            d.simpleDomainOn = false;
            d.amplificationOn = false;
            St st = STATES.get(p.getUUID());
            if (st != null) {
                st.p = p;
                st.sd = st.amp = st.rct = false;
            }
        }
    }

    /** Domain entry and exit keep the same player; the state follows it (attribute modifiers stay on the entity). */
    @SubscribeEvent
    static void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            St st = STATES.get(p.getUUID());
            if (st != null) {
                st.p = p;
                if (st.sd) speedCap(p, st, true);
            }
            Tracked.mark(p);
        }
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        STATES.clear();
    }

    /** Marks RCT as just used (debug Fatigue changes start from now, not from the last real use). */
    public static void touchRct(ServerPlayer p) {
        state(p).rctLastUse = p.level().getGameTime();
    }

    /** For tests: true if a counter state entry exists. */
    public static boolean tracking(Player p) {
        return STATES.containsKey(p.getUUID());
    }

    /** For tests: runs one counter tick for a player that is not in the server's tick (fake players are). */
    public static void tickNow(ServerPlayer p) {
        St st = STATES.get(p.getUUID());
        if (st != null) tick(st, p.level().getGameTime());
    }
}
