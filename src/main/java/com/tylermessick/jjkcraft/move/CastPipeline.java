package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.net.C2SCastRequest;
import com.tylermessick.jjkcraft.net.S2CCastEnd;
import com.tylermessick.jjkcraft.net.S2CCastRejected;
import com.tylermessick.jjkcraft.net.S2CCastStart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The cast pipeline (Build spec section 5), server-authoritative:
 * <pre>
 * C2S_CastRequest{slot, press|release, hold, look, targetId?}
 *   VALIDATE: technique owns move; grade/fingers unlocked; not burnout (unless tag 'tool'); not in Cinematic Lock;
 *             not on cooldown; ce >= moveCost; not simpleDomainOn/amplificationOn; not mid-cast
 *     fail -> S2C_CastRejected{reason} to the caster (fizzle) -> IDLE
 *     ok   -> spend CE; set cooldown; broadcast S2C_CastStart{caster, moveId, seed}; cast clip, hand sign, cast + voice sound
 *   CHARGING (input charge, or hold with charge_t) --release or charge_t--> ACTIVE
 *            --damaged >= 25% max HP while charging--> INTERRUPTED (refund 50% CE) -> IDLE
 *   ACTIVE: [cinematic? CinematicLock.begin, executor starts at the impact mark] executor.start, then tick until false
 *   RECOVERY: until the cast clip has played out -> IDLE
 * Toggles (input "toggle"): a press switches them on (validated) or off; they run beside casts, draining ce_per_s,
 * and stop at 0 CE, on burnout, on the toggle press, or when the executor's tick returns false.
 * </pre>
 * Technique change, death and logout stop everything and discard what the caster owns ({@link Owned}); a technique
 * change also clears cooldowns. Casts tick from the server tick, so every player in the list (test players too) runs.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class CastPipeline {
    private CastPipeline() {}

    /** Why a cast was refused. Lang key: jjkcraft.cast.reject.<name in lower case>. */
    public enum Reject {
        NONE, NOT_OWNED, LOCKED, BURNOUT, CINEMATIC, COOLDOWN, LOW_CE, LOW_HP, STATE, BUSY, UNKNOWN, NEEDS,
        /** M5-b: Cursed Speech after a throat-strain overflow (no voice for 30 s). */
        SILENCED;

        public String langKey() {
            return "jjkcraft.cast.reject." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Damage while charging, as a fraction of max HP, that interrupts the charge (section 5). */
    public static final float INTERRUPT_HP_FRACTION = 0.25f;
    /** CE refunded on an interrupt (section 5). */
    public static final float INTERRUPT_REFUND = 0.5f;

    /**
     * Domain hooks (M3 domain content): a move cast for free (no CE, no cooldown, no toggle drain), e.g. Ten Shadows
     * summons inside the caster's own Chimera Shadow Garden; and a player who cannot act at all (Unlimited Void's
     * information overload), refused like a cinematic lock.
     */
    public static java.util.function.BiPredicate<ServerPlayer, MoveDef> FREE = (pl, mv) -> false;
    public static java.util.function.Predicate<ServerPlayer> STUNNED = pl -> false;
    /** GameTests: fake players (never in the player list) whose casts the server tick still runs. */
    public static final Map<UUID, ServerPlayer> TEST_PLAYERS = new java.util.concurrent.ConcurrentHashMap<>();
    /** HP a move's hp_cost still takes from the caster's health after any reserve paid its share (Blood Packs). */
    public static java.util.function.BiFunction<ServerPlayer, Float, Float> HP_COST = (pl, hp) -> hp;
    /** HP worth of reserve the caster can spend on hp_cost (Blood Packs; 0 by default). */
    public static java.util.function.ToDoubleFunction<ServerPlayer> HP_RESERVE = pl -> 0;
    /** M5 (vows, confiscation, Hollow Wicker Basket, a trial in session): a pure extra VALIDATE check, NONE to pass. */
    public static java.util.function.BiFunction<ServerPlayer, MoveDef, Reject> GATE = (pl, mv) -> Reject.NONE;
    /** M5 (time vow): runs once a cast has passed every check, before anything is spent; may refuse (and act). */
    public static java.util.function.BiFunction<ServerPlayer, MoveDef, Reject> COMMIT = (pl, mv) -> Reject.NONE;

    static final class Cast {
        final String slot;
        final MoveDef move;
        final MoveExecutor exec;
        final Ctx ctx;
        final @Nullable JjkAnimations.Clip clip;
        float damageWhileCharging;
        boolean waitingImpact;
        long recoveryUntil;

        Cast(String slot, MoveDef move, MoveExecutor exec, Ctx ctx) {
            this.slot = slot; this.move = move; this.exec = exec; this.ctx = ctx;
            this.clip = ctx.clip();
        }
    }

    static final class State {
        @Nullable Cast cast;
        final Map<String, Cast> toggles = new LinkedHashMap<>();
        @Nullable ResourceLocation technique;
        boolean seen;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final java.util.Set<String> MISSING_CINEMATICS = new java.util.HashSet<>();

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new State());
    }

    // ---------------------------------------------------------------- requests

    public static Reject handle(ServerPlayer p, C2SCastRequest req) {
        if (req.phase() == C2SCastRequest.RELEASE) {
            release(p, req.slot());
            return Reject.NONE;
        }
        return press(p, req.slot(), req.hold(), req.look(), req.targetId());
    }

    /** A slot key went down (or a hold was recognised). Returns NONE when the cast (or toggle switch) went through. */
    public static Reject press(ServerPlayer p, String slot, boolean hold, Vec3 look, int targetId) {
        if (!Moves.SLOTS.contains(slot)) return Reject.UNKNOWN;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        State st = state(p);
        checkTechnique(p, d, st);
        Optional<MoveDef> om = Moves.inSlot(p.registryAccess(), d, slot, hold);
        if (om.isEmpty()) return reject(p, slot, "", Reject.UNKNOWN);
        MoveDef m = om.get();
        boolean holdVariant = hold && (m.tapOrHold() || "hold".equals(m.input()));
        ResourceLocation key = Moves.key(m);

        // a toggle that is on switches off without any check
        Cast on = st.toggles.get(m.id());
        if (on != null) {
            endToggle(p, st, on, MoveExecutor.StopReason.TOGGLED_OFF, S2CCastEnd.TOGGLED_OFF);
            return Reject.NONE;
        }
        Reject r = validate(p, d, m);
        if (r == Reject.NONE && !m.isToggle() && st.cast != null) r = Reject.BUSY;
        if (r != Reject.NONE) return reject(p, slot, m.id(), r);
        MoveExecutor exec = Executors.create(m.executor(), m.id());
        if (exec == null) {
            JjkCraft.LOG.error("move {} names unknown executor '{}'", m.id(), m.executor());
            return reject(p, slot, m.id(), Reject.UNKNOWN);
        }
        Reject need;
        try {
            need = exec.precheck(p, m);
        } catch (Throwable ex) {
            JjkCraft.LOG.error("precheck of move {} failed", m.id(), ex);
            need = Reject.UNKNOWN;
        }
        if (need != Reject.NONE) return reject(p, slot, m.id(), need);
        Reject commit = COMMIT.apply(p, m);
        if (commit != Reject.NONE) return reject(p, slot, m.id(), commit);

        long now = p.level().getGameTime();
        int seed = (int) (now * 31L + p.getId() * 7919L + m.id().hashCode());
        Vec3 dir = look == null || !Double.isFinite(look.lengthSqr()) || look.lengthSqr() < 1e-6 ? p.getLookAngle() : look;
        Entity tgt = targetId >= 0 ? p.level().getEntity(targetId) : null;
        int tid = tgt != null && tgt != p && tgt.distanceToSqr(p) < 96 * 96 ? targetId : -1;
        Ctx ctx = new Ctx(p, m, dir, tid, holdVariant, seed);

        if (m.isToggle()) {
            Cast c = new Cast(slot, m, exec, ctx);
            st.toggles.put(m.id(), c);
            announce(p, m, ctx, true);
            ctx.phase = Ctx.Phase.ACTIVE;
            ctx.activeStart = now;
            safe(p, c, () -> c.exec.start(ctx));
            CeSystem.sync(p, true);
            return Reject.NONE;
        }

        // spend, cooldown, broadcast
        boolean free = FREE.test(p, m);
        float cost = free ? 0f : Moves.cost(d, m);
        d.ce = Math.max(0f, d.ce - cost);
        ctx.spent = cost;
        if (m.cost().hpCost() > 0 && !free) {
            float hp = HP_COST.apply(p, m.cost().hpCost()); // a Blood Pack reserve pays first (Blood Manipulation)
            if (hp > 0) p.setHealth(Math.max(1f, p.getHealth() - hp));
        }
        if (m.cooldownT() > 0 && !free) d.cooldowns.put(key, now + m.cooldownT());
        Cast c = new Cast(slot, m, exec, ctx);
        st.cast = c;
        announce(p, m, ctx, false);
        CeSystem.sync(p, true);
        boolean charges = "charge".equals(m.input()) || (holdVariant && m.chargeT() > 0);
        if (!charges) activate(p, c);
        return Reject.NONE;
    }

    /** The slot key came up: ends a charge (fires early) and tells hold executors via ctx.released(). */
    public static void release(ServerPlayer p, String slot) {
        State st = STATES.get(p.getUUID());
        if (st == null || st.cast == null || !st.cast.slot.equals(slot)) return;
        Cast c = st.cast;
        c.ctx.released = true;
        if (c.ctx.phase == Ctx.Phase.CHARGING) activate(p, c);
    }

    /** VALIDATE (section 5), in the spec's order. Pure on the player's state; nothing is spent. */
    public static Reject validate(ServerPlayer p, SorcererData d, MoveDef m) {
        long now = p.level().getGameTime();
        if (!p.isAlive() || p.isSpectator()) return Reject.STATE;
        if (!Moves.owns(p.registryAccess(), d, m)) return Reject.NOT_OWNED;
        if (!Moves.unlocked(d, m)) return Reject.LOCKED;
        Reject gate = GATE.apply(p, m);
        if (gate != Reject.NONE) return gate;
        if (d.burnedOut(now) && !m.tags().contains("tool")) return Reject.BURNOUT;
        if (Freeze.isLocked(p) || CinematicLock.isActive(p) || STUNNED.test(p)) return Reject.CINEMATIC;
        boolean free = FREE.test(p, m);
        Long ready = d.cooldowns.get(Moves.key(m));
        if (ready != null && ready > now && !free) return Reject.COOLDOWN;
        float need = free ? 0f : m.isToggle() ? Moves.drainPerTick(m) : Moves.cost(d, m);
        if (d.ce < need || (m.isToggle() && d.ce <= 0)) return Reject.LOW_CE;
        if (m.cost().hpCost() > 0 && p.getHealth() + HP_RESERVE.applyAsDouble(p) <= m.cost().hpCost()) return Reject.LOW_HP;
        if (d.simpleDomainOn || d.amplificationOn) return Reject.STATE;
        return Reject.NONE;
    }

    private static Reject reject(ServerPlayer p, String slot, String moveId, Reject r) {
        PacketDistributor.sendToPlayer(p, new S2CCastRejected(slot, moveId, r.ordinal()));
        return r;
    }

    /** S2C_CastStart to the caster and trackers, the cast clip, cast + voice sounds. */
    private static void announce(ServerPlayer p, MoveDef m, Ctx ctx, boolean toggle) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new S2CCastStart(p.getId(), m.id(), ctx.seed(), ctx.hold(), toggle));
        JjkAnimations.Clip clip = ctx.clip();
        if (clip != null) JjkAnimations.play(p, clip.name());
        ctx.sound("cast");
        ctx.sound("voice");
    }

    private static void activate(ServerPlayer p, Cast c) {
        Ctx ctx = c.ctx;
        ctx.phase = Ctx.Phase.ACTIVE;
        ctx.activeStart = p.level().getGameTime();
        String cine = c.move.cinematic().orElse(null);
        if (cine != null && !com.tylermessick.jjkcraft.cinematic.CinematicData.exists(cine)) {
            if (MISSING_CINEMATICS.add(cine)) JjkCraft.LOG.warn("move {}: cinematic {} is not authored yet; casting without it", c.move.id(), cine);
            cine = null;
        }
        // a charge move whose cinematic plays only on a full charge (Piercing Blood): an early release fires without it
        if (cine != null && c.move.chargeT() > 0 && ctx.params().b("cinematic_full_charge", false) && ctx.chargeTicks() < c.move.chargeT()) cine = null;
        if (cine != null) {
            c.waitingImpact = true;
            List<Entity> targets = new ArrayList<>();
            safe(p, c, () -> targets.addAll(c.exec.previewTargets(ctx)));
            CinematicLock.begin(cine, p, targets, () -> {
                // the cast was cleaned up (death, logout, technique change) or interrupted before the impact mark:
                // the lock still plays out and fires, but the move must not start for a caster who is gone
                if (ctx.phase == Ctx.Phase.DONE || p.isRemoved()) return;
                c.waitingImpact = false;
                ctx.inCinematic = true;
                ctx.activeStart = p.level().getGameTime();
                safe(p, c, () -> c.exec.start(ctx));
            }, () -> ctx.inCinematic = false);
        } else {
            safe(p, c, () -> c.exec.start(ctx));
        }
    }

    // ---------------------------------------------------------------- ticking

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        for (Map.Entry<UUID, State> en : new ArrayList<>(STATES.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
            if (p == null) p = TEST_PLAYERS.get(en.getKey());
            if (p == null) {
                STATES.remove(en.getKey());
                continue;
            }
            tick(p, en.getValue());
        }
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) state(sp);
    }

    static void tick(ServerPlayer p, State st) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        checkTechnique(p, d, st);
        long now = p.level().getGameTime();
        Cast c = st.cast;
        if (c != null) {
            Ctx ctx = c.ctx;
            switch (ctx.phase) {
                case CHARGING -> {
                    ctx.chargeTicks++;
                    safe(p, c, () -> c.exec.chargeTick(ctx));
                    int charge = c.move.chargeT();
                    if (charge > 0 && ctx.chargeTicks >= charge) activate(p, c);
                }
                case ACTIVE -> {
                    if (!c.waitingImpact) {
                        boolean[] more = {false};
                        if (!safe(p, c, () -> more[0] = c.exec.tick(ctx))) more[0] = false;
                        if (!more[0] && st.cast == c) finish(p, c, now);
                    }
                }
                case RECOVERY -> {
                    if (now >= c.recoveryUntil) {
                        ctx.phase = Ctx.Phase.DONE;
                        st.cast = null;
                    }
                }
                default -> st.cast = null;
            }
        }
        if (!st.toggles.isEmpty()) {
            boolean synced = false;
            for (Cast t : new ArrayList<>(st.toggles.values())) {
                float drain = FREE.test(p, t.move) ? 0f : Moves.drainPerTick(t.move);
                if (d.burnedOut(now) && !t.move.tags().contains("tool")) {
                    endToggle(p, st, t, MoveExecutor.StopReason.OUT_OF_CE, S2CCastEnd.OUT_OF_CE);
                    continue;
                }
                if (drain > 0 && (d.ce < drain || d.ce <= 0)) {
                    d.ce = 0;
                    endToggle(p, st, t, MoveExecutor.StopReason.OUT_OF_CE, S2CCastEnd.OUT_OF_CE);
                    synced = true;
                    continue;
                }
                d.ce -= drain;
                boolean[] more = {false};
                if (!safe(p, t, () -> more[0] = t.exec.tick(t.ctx))) more[0] = false;
                if (!more[0] && st.toggles.get(t.move.id()) == t) {
                    st.toggles.remove(t.move.id());
                    sendEnd(p, t.move, S2CCastEnd.FINISHED);
                    synced = true;
                }
            }
            if (synced) CeSystem.sync(p, true);
        }
    }

    private static void finish(ServerPlayer p, Cast c, long now) {
        Ctx ctx = c.ctx;
        ctx.phase = Ctx.Phase.RECOVERY;
        long animEnd = ctx.castTick() + (c.clip == null ? 0 : c.clip.lengthTicks());
        c.recoveryUntil = Math.max(now, animEnd);
        if (c.clip != null && c.clip.kind() == JjkAnimations.Kind.UPPER_LOOP) JjkAnimations.stop(p, c.clip.name());
        sendEnd(p, c.move, S2CCastEnd.FINISHED);
    }

    private static void endToggle(ServerPlayer p, State st, Cast t, MoveExecutor.StopReason why, int reason) {
        st.toggles.remove(t.move.id());
        t.ctx.phase = Ctx.Phase.DONE;
        safe(p, t, () -> t.exec.stop(t.ctx, why));
        sendEnd(p, t.move, reason);
        CeSystem.sync(p, true);
    }

    private static void sendEnd(ServerPlayer p, MoveDef m, int reason) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new S2CCastEnd(p.getId(), m.id(), reason));
    }

    /** Runs executor code; an exception is logged, the cast is dropped, and the server carries on. */
    private static boolean safe(ServerPlayer p, Cast c, Runnable r) {
        try {
            r.run();
            return true;
        } catch (Throwable ex) {
            JjkCraft.LOG.error("executor '{}' failed in move {} for {}", c.move.executor(), c.move.id(), p.getGameProfile().getName(), ex);
            State st = STATES.get(p.getUUID());
            if (st != null && (st.cast == c || st.toggles.get(c.move.id()) == c)) {
                if (st.cast == c) st.cast = null;
                st.toggles.remove(c.move.id(), c);
                c.ctx.phase = Ctx.Phase.DONE;
                sendEnd(p, c.move, S2CCastEnd.CLEANUP);
            }
            return false;
        }
    }

    // ---------------------------------------------------------------- interrupt

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onDamage(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        State st = STATES.get(p.getUUID());
        if (st == null || st.cast == null || st.cast.ctx.phase != Ctx.Phase.CHARGING) return;
        Cast c = st.cast;
        c.damageWhileCharging += e.getNewDamage();
        if (c.damageWhileCharging >= INTERRUPT_HP_FRACTION * p.getMaxHealth()) interrupt(p, st, c);
    }

    /** CHARGING -> INTERRUPTED: refund 50% of the CE spent, stop the clip, tell clients. The cooldown stands. */
    static void interrupt(ServerPlayer p, State st, Cast c) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.ce = Math.min(CeSystem.maxCe(d), d.ce + c.ctx.spent * INTERRUPT_REFUND);
        st.cast = null;
        c.ctx.phase = Ctx.Phase.DONE;
        safe(p, c, () -> c.exec.stop(c.ctx, MoveExecutor.StopReason.INTERRUPTED));
        if (c.clip != null) JjkAnimations.stop(p, c.clip.name());
        sendEnd(p, c.move, S2CCastEnd.INTERRUPTED);
        CeSystem.sync(p, true);
    }

    // ---------------------------------------------------------------- cleanup

    private static void checkTechnique(ServerPlayer p, SorcererData d, State st) {
        if (!st.seen) {
            st.seen = true;
            st.technique = d.technique;
            return;
        }
        if (!Objects.equals(st.technique, d.technique)) {
            st.technique = d.technique;
            cleanup(p, true);
        }
    }

    /** Call after a player's technique changed: stops casts and toggles, discards owned things, clears cooldowns. */
    public static void onTechniqueChanged(ServerPlayer p) {
        State st = state(p);
        st.technique = p.getData(ModAttachments.SORCERER).technique;
        st.seen = true;
        cleanup(p, true);
    }

    /** Stops every cast and toggle of {@code p} and discards what it owns. */
    public static void cleanup(ServerPlayer p, boolean clearCooldowns) {
        State st = STATES.get(p.getUUID());
        if (st != null) {
            if (st.cast != null) {
                Cast c = st.cast;
                st.cast = null;
                if (c.ctx.phase != Ctx.Phase.RECOVERY) safe(p, c, () -> c.exec.stop(c.ctx, MoveExecutor.StopReason.CLEANUP));
                c.ctx.phase = Ctx.Phase.DONE;
                if (c.clip != null) JjkAnimations.stop(p, c.clip.name());
                sendEnd(p, c.move, S2CCastEnd.CLEANUP);
            }
            for (Cast t : new ArrayList<>(st.toggles.values())) {
                st.toggles.remove(t.move.id());
                safe(p, t, () -> t.exec.stop(t.ctx, MoveExecutor.StopReason.CLEANUP));
                sendEnd(p, t.move, S2CCastEnd.CLEANUP);
            }
        }
        Owned.clear(p.getUUID());
        if (clearCooldowns) p.getData(ModAttachments.SORCERER).cooldowns.clear();
        CeSystem.sync(p, true);
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) cleanup(p, false);
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            cleanup(p, false);
            STATES.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        STATES.clear();
        Owned.clearAll();
        Fx.clearRoots();
    }

    // ---------------------------------------------------------------- queries (HUD, tests, other systems)

    /** The phase of the player's current cast, or null when idle. */
    @Nullable
    public static Ctx.Phase phase(ServerPlayer p) {
        State st = STATES.get(p.getUUID());
        return st == null || st.cast == null ? null : st.cast.ctx.phase;
    }

    @Nullable
    public static MoveDef current(ServerPlayer p) {
        State st = STATES.get(p.getUUID());
        return st == null || st.cast == null ? null : st.cast.move;
    }

    public static boolean toggleOn(ServerPlayer p, String moveId) {
        State st = STATES.get(p.getUUID());
        return st != null && st.toggles.containsKey(moveId);
    }

    /** Frees the player from any cast (tests, admin). */
    public static void reset(ServerPlayer p) {
        cleanup(p, false);
        STATES.remove(p.getUUID());
    }
}
