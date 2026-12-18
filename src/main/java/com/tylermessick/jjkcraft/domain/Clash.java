package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.net.S2CClashState;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Domain Clash (Build spec section 5): a domain starting CASTING within the sum of both radii of another CASTING or
 * built domain, cast at most 120t apart (or from inside it: a counter-domain), clashes with it.
 * <pre>
 * BEAT every 10t, 12 beats (120t). A press counts if its tick is within +-3t of a beat, once per beat per side:
 *   bar += refinement (side A, the domain that was there first) or -= refinement (side B). Range -100..100.
 * A press away from every beat window, or a second press in one window, is a miss: that side also loses the next beat.
 * Either edge -> that side wins. Timeout (last beat + window + 6t of network grace): |bar| < 10 both collapse,
 * else the bar's sign wins. Winner proceeds to BUILDING with the loser inside; the loser is cancelled with burnout and
 * gets no sure-hit. Mobs press each beat with accuracy 0.5 .. 0.9 by grade.
 * </pre>
 * Latency: the client stamps each press with Keys.serverTickEstimate (its clock plus half its ping). The server takes
 * the stamp when it is no newer than now + 1 and no older than 8t (anything else uses the arrival tick), the way
 * Black Flash judges its window, so a player with up to ~400 ms of ping is judged on what they saw.
 */
public final class Clash {
    public static final int BEAT_T = 10, BEATS = 12, WINDOW = 3, STAMP_MAX_AGE = 8, LATE_GRACE = 6, START_SPAN = 120;
    public static final float EDGE = 100f, TIE_BAND = 10f;
    /** Ticks the end result stays on the clients' bar. */
    public static final int SHOW_RESULT_T = 30;

    static final List<Clash> ALL = new ArrayList<>();
    private static int nextId = 1;

    public final int id = nextId++;
    public final DomainInstance a, b;
    public final long start;
    float bar;
    final boolean[] usedA = new boolean[BEATS + 2], usedB = new boolean[BEATS + 2];
    int lockA = -1, lockB = -1;
    int lastA, lastB;
    /** -1 running, 0 A, 1 B, 2 tie. */
    int winner = -1;
    boolean done;
    long endedAt;
    final Random rng;

    private Clash(DomainInstance a, DomainInstance b, long now) {
        this.a = a;
        this.b = b;
        this.start = now;
        this.rng = new Random(now * 131 + a.id * 31L + b.id);
        for (DomainInstance d : new DomainInstance[]{a, b}) {
            d.clash = this;
            d.phaseBeforeClash = d.phase;
            d.clashStartedAt = now;
            d.phase = S2CDomainState.CLASH;
            d.setBarrierPhase(S2CDomainState.CLASH, now);
            d.sendAll();
        }
        sound("jjkcraft:clash.beat", 1.4f, 0.8f);
        sendState();
        JjkCraft.LOG.info("domain clash {}: {} (refinement {}) vs {} (refinement {})", id, a, a.refinement, b, b.refinement);
    }

    public float bar() {
        return bar;
    }

    public int winner() {
        return winner;
    }

    public boolean done() {
        return done;
    }

    /** The clash {@code inst} is in, if any. */
    @Nullable
    public static Clash of(DomainInstance inst) {
        return inst.clash;
    }

    public static List<Clash> all() {
        return List.copyOf(ALL);
    }

    // ---------------------------------------------------------------- start

    /** Called when {@code n} starts CASTING: clashes with the nearest domain the rule allows. */
    static void maybeStart(DomainInstance n, long now) {
        DomainInstance best = null;
        double bestD = Double.MAX_VALUE;
        for (DomainInstance x : DomainManager.ALL) {
            if (x == n || x.clash != null || x.ownerId.equals(n.ownerId)) continue;
            if (x.phase != S2CDomainState.CASTING && x.phase != S2CDomainState.BUILDING && x.phase != S2CDomainState.ACTIVE) continue;
            boolean counter = x.hasOccupant(n.owner);
            boolean near = x.world == n.world && x.center.distanceTo(n.center) <= x.radius + n.radius
                    && Math.abs(n.castStart - x.castStart) <= START_SPAN;
            if (!counter && !near) continue;
            double d = counter ? -1 : x.center.distanceTo(n.center);
            if (d < bestD) {
                bestD = d;
                best = x;
            }
        }
        if (best != null) ALL.add(new Clash(best, n, now));
    }

    // ---------------------------------------------------------------- presses

    /** C2S_ClashPress from {@code p}. */
    public static void onPress(ServerPlayer p, long clientTick) {
        for (Clash c : ALL) {
            if (c.done) continue;
            if (c.a.ownerId.equals(p.getUUID())) c.press(true, effectiveTick(p.level().getGameTime(), clientTick));
            else if (c.b.ownerId.equals(p.getUUID())) c.press(false, effectiveTick(p.level().getGameTime(), clientTick));
        }
    }

    /** The tick a press is judged by: the client's stamp when plausible, otherwise the arrival tick. */
    public static long effectiveTick(long serverNow, long clientTick) {
        return clientTick <= serverNow + 1 && clientTick >= serverNow - STAMP_MAX_AGE ? clientTick : serverNow;
    }

    /** Index of the beat whose window holds {@code tick}, or -1. */
    public int beatAt(long tick) {
        long t = tick - start;
        int k = (int) Math.round(t / (double) BEAT_T);
        if (k < 1 || k > BEATS) return -1;
        return Math.abs(t - (long) k * BEAT_T) <= WINDOW ? k : -1;
    }

    /** A press by side A (true) or B at server tick {@code tick}. Returns true when it was a clean beat. */
    public boolean press(boolean sideA, long tick) {
        if (done) return false;
        int k = beatAt(tick);
        boolean[] used = sideA ? usedA : usedB;
        int lock = sideA ? lockA : lockB;
        DomainInstance side = sideA ? a : b;
        if (k > 0 && !used[k] && lock != k) {
            used[k] = true;
            bar = Math.max(-EDGE, Math.min(EDGE, bar + (sideA ? side.refinement : -side.refinement)));
            if (sideA) lastA = k;
            else lastB = k;
            soundAt(side.owner, "jjkcraft:clash.clean", 1.1f, 1f);
            if (Math.abs(bar) >= EDGE) resolve(bar > 0 ? 0 : 1, side.world.getGameTime());
            else sendState();
            return true;
        }
        // a miss: off the beat, or a second press in one window; the side stumbles and loses the next beat
        long t = tick - start;
        int next = (int) Math.floor(t / (double) BEAT_T) + 1;
        if (k > 0 && used[k]) next = k + 1;
        if (sideA) {
            lockA = next;
            lastA = -Math.max(1, Math.min(BEATS, next));
        } else {
            lockB = next;
            lastB = -Math.max(1, Math.min(BEATS, next));
        }
        if (side.owner instanceof ServerPlayer sp && !(sp instanceof FakePlayer)) {
            Holder<SoundEvent> s = Moves.sound("jjkcraft:clash.miss");
            if (s != null) sp.playNotifySound(s.value(), SoundSource.PLAYERS, 0.9f, 1f);
        }
        sendState();
        return false;
    }

    // ---------------------------------------------------------------- tick

    static void tickAll() {
        for (Clash c : new ArrayList<>(ALL)) {
            try {
                c.tick();
            } catch (Throwable t) {
                JjkCraft.LOG.error("domain clash {} failed; dropping it", c.id, t);
                c.abort();
            }
        }
        ALL.removeIf(c -> c.done && c.a.world.getGameTime() - c.endedAt > SHOW_RESULT_T);
    }

    void tick() {
        if (done) return;
        long now = a.world.getGameTime();
        if (!a.ownerValid()) {
            forfeit(a, now);
            return;
        }
        if (!b.ownerValid()) {
            forfeit(b, now);
            return;
        }
        long t = now - start;
        if (t > 0 && t % BEAT_T == 0 && t / BEAT_T <= BEATS) {
            int k = (int) (t / BEAT_T);
            sound("jjkcraft:clash.beat", 1.0f, 1f);
            if (!a.ownerIsPlayer && rng.nextFloat() < a.accuracy) press(true, now);
            if (done) return;
            if (!b.ownerIsPlayer && rng.nextFloat() < b.accuracy) press(false, now);
            if (done) return;
            sendState();
            if (k == BEATS) JjkCraft.LOG.info("domain clash {}: last beat, bar {}", id, bar);
        }
        if (t >= (long) BEATS * BEAT_T + WINDOW + LATE_GRACE) {
            if (Math.abs(bar) < TIE_BAND) resolve(2, now);
            else resolve(bar > 0 ? 0 : 1, now);
        }
    }

    /** {@code quitter} died, logged out or lost its technique: the other side wins. */
    void forfeit(DomainInstance quitter, long now) {
        if (done) return;
        resolve(quitter == a ? 1 : 0, now);
    }

    /** Drops the clash with no outcome (server stop, /jjk domain end). */
    void abort() {
        if (done) return;
        done = true;
        endedAt = a.world.getGameTime();
        for (DomainInstance d : new DomainInstance[]{a, b}) {
            d.clash = null;
            if (d.phase == S2CDomainState.CLASH) d.phase = d.phaseBeforeClash;
        }
        winner = 2;
        sendState();
    }

    // ---------------------------------------------------------------- outcome

    void resolve(int w, long now) {
        if (done) return;
        done = true;
        winner = w;
        endedAt = now;
        a.clash = null;
        b.clash = null;
        sendState();
        sound("jjkcraft:clash.end", 2.0f, 1f);
        JjkCraft.LOG.info("domain clash {} ended: {} (bar {})", id, w == 0 ? "A wins" : w == 1 ? "B wins" : "tie", bar);
        if (w == 2) {
            lose(a, DomainInstance.End.CLASH_TIE, now);
            lose(b, DomainInstance.End.CLASH_TIE, now);
            return;
        }
        DomainInstance win = w == 0 ? a : b, lost = w == 0 ? b : a;
        // a counter-domain cast from inside a built closed domain: the winner takes over that domain's place
        boolean takeOver = win.activeStart == 0 && lost.activeStart != 0 && lost.closed() && lost.hasOccupant(win.owner);
        ServerLevel lostWorld = lost.world;
        Vec3 lostCenter = lost.center;
        lose(lost, DomainInstance.End.CLASH_LOST, now);
        SorcererData wd = win.ownerData();
        if (wd != null) {
            wd.clashWins++;
            DomainManager.recomputeMastery(wd);
            if (win.owner instanceof ServerPlayer sp) CeSystem.sync(sp, true);
        }
        LivingEntity loserBody = lost.owner;
        if (win.activeStart == 0) {
            if (takeOver) win.relocate(lostWorld, lostCenter);
            if (loserBody != null && loserBody.isAlive()) win.forced.add(loserBody);
            win.beginBuilding(now);
        } else {
            win.phase = win.phaseBeforeClash;
            win.endTick += now - win.clashStartedAt;
            win.setBarrierPhase(win.phase, now);
            if (loserBody != null && loserBody.isAlive() && !win.hasMember(loserBody)) win.pullIn(loserBody);
            win.sendAll();
        }
    }

    private static void lose(DomainInstance d, DomainInstance.End why, long now) {
        d.clash = null;
        if (d.activeStart == 0) {
            d.cancel(why, 0f, true, now);
        } else {
            d.phase = d.phaseBeforeClash;
            d.collapse(why, now);
        }
    }

    // ---------------------------------------------------------------- client state

    S2CClashState packet() {
        return new S2CClashState(id, a.owner == null ? -1 : a.owner.getId(), b.owner == null ? -1 : b.owner.getId(),
                a.def.id(), b.def.id(), a.refinement, b.refinement, bar, start, BEAT_T, BEATS, WINDOW, lastA, lastB, winner);
    }

    void sendState() {
        S2CClashState p = packet();
        for (DomainInstance d : new DomainInstance[]{a, b}) {
            if (d.owner instanceof ServerPlayer sp && !(sp instanceof FakePlayer) && !sp.isRemoved()) PacketDistributor.sendToPlayer(sp, p);
        }
    }

    private void sound(String id, float vol, float pitch) {
        soundAt(a.owner, id, vol, pitch);
        if (b.owner != null && (a.owner == null || b.owner.level() != a.owner.level() || b.owner.distanceTo(a.owner) > 8)) soundAt(b.owner, id, vol, pitch);
    }

    private static void soundAt(@Nullable Entity e, String id, float vol, float pitch) {
        if (e != null && !e.isRemoved()) Moves.play(e, id, vol, pitch);
    }

    static void clear() {
        ALL.clear();
    }
}
