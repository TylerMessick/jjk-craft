package com.tylermessick.jjkcraft.sentencing;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.domain.Counters;
import com.tylermessick.jjkcraft.domain.DomainInstance;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.sentencing.SentencingMoves;
import com.tylermessick.jjkcraft.sentencing.Court.Verdict;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deadly Sentencing's sure-hit (executor "trial"): the courtroom holds a trial instead of dealing damage.
 * <pre>
 * ACTIVE start: the defendant is the occupant no counter protects with the heaviest record (players first on a tie);
 *               prosecutor (the caster) and defendant are set at their stands facing the bench, Judgeman takes his seat
 * READ   settle_t + read_t: the court settles while the expansion cinematic ends (settle_t), then Judgeman reads the
 *                  charge (the heaviest count on the record) to everyone in the courtroom
 * ANSWER answer_t: defendant and prosecutor each pick an answer (or stay silent); ends early once both have answered
 * VERDICT: the gavel; the verdict cinematic (ds_verdict_*); on its impact mark the verdict lands:
 *          not guilty -> the domain ends (burnout); confiscation -> the defendant's technique is taken;
 *          death penalty -> the prosecutor may draw the Executioner's Sword against the convicted
 * DONE: the courtroom stands until its timer; violence is allowed again
 * </pre>
 * Until the verdict, no violence inside: every damage to or from a member of the domain is cancelled and technique
 * moves are refused.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Trial implements SureHit {
    public static final String NAME = "trial";
    public static final String NO_VIOLENCE = "no_violence";
    public static final int READ = 0, ANSWER = 1, VERDICT = 2, DONE = 3;

    /** Court layout: the stands 3 blocks behind the centre and 2.5 to either side, the bench 7 ahead. */
    public static final double STAND_BACK = 3.0, STAND_SIDE = 2.5, BENCH_AHEAD = 7.0, SEAT_UP = 2.2, SEAT_BACK = 1.5;

    public static final class Session {
        public final DomainView domain;
        public final Vec3 axis;
        @Nullable public LivingEntity defendant;
        @Nullable public Judgeman judge;
        public List<ActionLog.Entry> record = List.of();
        @Nullable public Court.Count charge;
        public int phase = READ;
        public long phaseStart;
        public int defendantAnswer = -1, prosecutorAnswer = -1;
        public Verdict verdict;
        public float score;
        public long readT, answerT, settleT;
        boolean readBegun;

        Session(DomainView d, Vec3 axis) {
            this.domain = d;
            this.axis = axis;
        }

        public Vec3 bench() {
            return domain.center().add(axis.scale(BENCH_AHEAD));
        }

        public Vec3 right() {
            return new Vec3(-axis.z, 0, axis.x);
        }

        public Vec3 prosecutorStand() {
            return domain.center().subtract(axis.scale(STAND_BACK)).add(right().scale(STAND_SIDE));
        }

        public Vec3 defendantStand() {
            return domain.center().subtract(axis.scale(STAND_BACK)).subtract(right().scale(STAND_SIDE));
        }

        public boolean inSession() {
            return phase < DONE;
        }
    }

    public static final Map<DomainView, Session> SESSIONS = new ConcurrentHashMap<>();

    public static void init() {
        var prev = CastPipeline.GATE;
        CastPipeline.GATE = (p, m) -> {
            Reject r = prev.apply(p, m);
            if (r != Reject.NONE) return r;
            return sessionOf(p) != null ? Reject.STATE : Reject.NONE;
        };
    }

    /** The running (unverdicted) trial {@code e} takes part in, or null. */
    @Nullable
    public static Session sessionOf(Entity e) {
        if (SESSIONS.isEmpty()) return null;
        for (Session s : SESSIONS.values()) {
            if (!s.inSession()) continue;
            if (s.domain.owner() == e || s.domain.occupants().contains(e)) return s;
        }
        return null;
    }

    @Nullable
    public static Session sessionFor(DomainView d) {
        return SESSIONS.get(d);
    }

    // ------------------------------------------------------------------ SureHit

    @Override
    public void start(DomainView d, Map<String, JsonElement> params) {
        LivingEntity owner = d.owner();
        Vec3 look = owner.getLookAngle();
        Vec3 axis = Fx.flat(look);
        if (axis.lengthSqr() < 1e-4) axis = new Vec3(0, 0, 1);
        Session s = new Session(d, axis.normalize());
        s.readT = intParam(params, "read_t", 40);
        s.answerT = intParam(params, "answer_t", 200);
        s.settleT = intParam(params, "settle_t", 0);
        long now = d.level().getGameTime();
        // READ counts from after the settle: the charge is read once the expansion cinematic has ended
        s.phaseStart = now + s.settleT;
        s.defendant = pickDefendant(d);
        if (s.defendant != null) {
            s.record = ActionLog.recent(s.defendant);
            s.charge = Court.charge(s.record);
        }
        SESSIONS.put(d, s);
        seat(s);
        place(s, owner, s.prosecutorStand());
        if (s.defendant != null) place(s, s.defendant, s.defendantStand());
        if (s.settleT <= 0) readCharge(s);
        TrialNet.broadcast(s);
    }

    /** Judgeman reads the charge from the bench. */
    static void readCharge(Session s) {
        s.readBegun = true;
        // the stands again: the expansion cinematic holds everyone where they stood until it ends
        if (s.settleT > 0) {
            place(s, s.domain.owner(), s.prosecutorStand());
            if (s.defendant != null && s.defendant.isAlive()) place(s, s.defendant, s.defendantStand());
        }
        Vec3 b = s.bench();
        s.domain.level().playSound(null, b.x, b.y, b.z, com.tylermessick.jjkcraft.vow.VowSounds.TRIAL_CHARGE.get(), SoundSource.PLAYERS, 1.4f, 1f);
        if (s.judge != null) s.judge.act(Judgeman.ACT_READ);
    }

    static int intParam(Map<String, JsonElement> p, String k, int def) {
        JsonElement e = p.get(k);
        return e == null ? def : e.getAsInt();
    }

    @Nullable
    static LivingEntity pickDefendant(DomainView d) {
        LivingEntity best = null;
        float bestScore = -1;
        for (LivingEntity o : d.occupants()) {
            if (Counters.blocksSureHit(o, d.owner())) continue;
            float sc = Court.severity(ActionLog.recent(o)) + (o instanceof Player ? 0.01f : 0f);
            if (best == null || sc > bestScore) {
                best = o;
                bestScore = sc;
            }
        }
        return best;
    }

    static void seat(Session s) {
        ServerLevel level = s.domain.level();
        Judgeman j = SentencingMoves.JUDGEMAN.get().create(level);
        if (j == null) return;
        // on the seat behind the bench (the client draws the judge 2.1x: it looms over the bench)
        Vec3 at = s.bench().add(s.axis.scale(SEAT_BACK)).add(0, SEAT_UP, 0);
        float yaw = (float) Math.toDegrees(Math.atan2(-s.axis.x, s.axis.z)) + 180f;
        j.moveTo(at.x, at.y, at.z, yaw, 0);
        j.setYHeadRot(yaw);
        j.setYBodyRot(yaw);
        j.seat(s.domain.owner());
        level.addFreshEntity(j);
        s.judge = j;
    }

    static void place(Session s, LivingEntity e, Vec3 stand) {
        Vec3 at = Fx.surface(s.domain.level(), stand.add(0, 2, 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-s.axis.x, s.axis.z));
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
        e.setXRot(0);
        if (e instanceof ServerPlayer sp && sp.connection != null) sp.connection.teleport(at.x, at.y, at.z, yaw, 0);
        else e.teleportTo(at.x, at.y, at.z);
        e.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void apply(DomainView d, LivingEntity occupant, Map<String, JsonElement> params) {
        // the trial is the sure-hit; it runs in tick()
    }

    @Override
    public void tick(DomainView d, Map<String, JsonElement> params) {
        Session s = SESSIONS.get(d);
        if (s == null) return;
        long now = d.level().getGameTime();
        long in = now - s.phaseStart;
        if (s.inSession() && now % 5 == 0) {
            Fx.root(d.owner(), 8);
            if (s.defendant != null && s.defendant.isAlive()) Fx.root(s.defendant, 8);
        }
        switch (s.phase) {
            case READ -> {
                if (!s.readBegun && in >= 0) readCharge(s);
                if (s.defendant == null || !s.defendant.isAlive()) {
                    s.verdict = Verdict.NOT_GUILTY;
                    toVerdict(s, now);
                } else if (in >= s.readT) {
                    s.phase = ANSWER;
                    s.phaseStart = now;
                    if (!(s.defendant instanceof Player)) s.defendantAnswer = Court.SILENT;
                    if (!(d.owner() instanceof Player)) s.prosecutorAnswer = Court.RECORD;
                    TrialNet.broadcast(s);
                }
            }
            case ANSWER -> {
                boolean both = s.defendantAnswer >= 0 && s.prosecutorAnswer >= 0;
                if (in >= s.answerT || (both && in >= 20) || s.defendant == null || !s.defendant.isAlive()) {
                    if (s.defendantAnswer < 0) s.defendantAnswer = Court.SILENT;
                    if (s.prosecutorAnswer < 0) s.prosecutorAnswer = Court.SILENT;
                    s.score = Court.judge(s.record, s.defendantAnswer, s.prosecutorAnswer);
                    s.verdict = s.defendant == null || !s.defendant.isAlive() ? Verdict.NOT_GUILTY : Court.verdict(s.score);
                    toVerdict(s, now);
                }
            }
            default -> {}
        }
    }

    static void toVerdict(Session s, long now) {
        s.phase = VERDICT;
        s.phaseStart = now;
        if (s.judge != null) s.judge.act(Judgeman.ACT_SLAM);
        TrialNet.broadcast(s);
        LivingEntity owner = s.domain.owner();
        List<Entity> targets = new ArrayList<>();
        if (s.defendant != null && s.defendant.isAlive()) targets.add(s.defendant);
        String cine = "ds_verdict_" + s.verdict.name().toLowerCase();
        CinematicLock.begin(cine, owner, targets, () -> land(s));
    }

    /** The verdict lands (the cinematic's impact mark: the gavel strikes). */
    static void land(Session s) {
        if (s.phase == DONE) return;
        s.phase = DONE;
        ServerLevel level = s.domain.level();
        long now = level.getGameTime();
        Vec3 b = s.bench();
        level.playSound(null, b.x, b.y, b.z, com.tylermessick.jjkcraft.vow.VowSounds.TRIAL_GAVEL.get(), SoundSource.PLAYERS, 2f, 1f);
        switch (s.verdict) {
            case NOT_GUILTY -> {
                level.playSound(null, b.x, b.y, b.z, com.tylermessick.jjkcraft.vow.VowSounds.VERDICT_NOT_GUILTY.get(), SoundSource.PLAYERS, 1.5f, 1f);
                if (s.domain instanceof DomainInstance di) DomainManager.end(di, DomainInstance.End.TIMER);
            }
            case CONFISCATION -> {
                level.playSound(null, b.x, b.y, b.z, com.tylermessick.jjkcraft.vow.VowSounds.VERDICT_GUILTY.get(), SoundSource.PLAYERS, 1.5f, 1f);
                if (s.defendant != null) {
                    Sanctions.confiscate(s.defendant, now);
                    level.playSound(null, s.defendant.blockPosition(), com.tylermessick.jjkcraft.vow.VowSounds.CONFISCATE.get(), SoundSource.PLAYERS, 1.3f, 1f);
                    SentencingMoves.fx(level, SentencingMoves.FX_CONFISCATE, s.defendant.position()).follow(s.defendant)
                            .size(s.defendant.getBbHeight()).life(40).spawn();
                }
            }
            case DEATH_PENALTY -> {
                level.playSound(null, b.x, b.y, b.z, com.tylermessick.jjkcraft.vow.VowSounds.VERDICT_GUILTY.get(), SoundSource.PLAYERS, 1.5f, 0.8f);
                if (s.defendant != null) Sanctions.convict(s.domain.owner(), s.defendant, now);
            }
        }
        TrialNet.broadcast(s);
    }

    @Override
    public void stop(DomainView d, Map<String, JsonElement> params) {
        Session s = SESSIONS.remove(d);
        if (s == null) return;
        if (s.judge != null) s.judge.discard();
        s.phase = DONE;
        TrialNet.end(s);
    }

    /** An answer from a participant's Trial screen. */
    public static void answer(ServerPlayer p, int answer) {
        for (Session s : SESSIONS.values()) {
            if (s.phase != ANSWER) continue;
            if (s.defendant == p && s.defendantAnswer < 0 && answer >= 0 && answer <= Court.SILENT) s.defendantAnswer = answer;
            else if (s.domain.owner() == p && s.prosecutorAnswer < 0 && answer >= 0 && answer <= Court.SILENT) s.prosecutorAnswer = answer;
            else continue;
            TrialNet.broadcast(s);
        }
    }

    // ------------------------------------------------------------------ no violence until the verdict

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncoming(LivingIncomingDamageEvent e) {
        if (SESSIONS.isEmpty() || e.getEntity().level().isClientSide) return;
        if (sessionOf(e.getEntity()) != null || (e.getSource().getEntity() != null && sessionOf(e.getSource().getEntity()) != null)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onAttack(AttackEntityEvent e) {
        if (!SESSIONS.isEmpty() && !e.getEntity().level().isClientSide && sessionOf(e.getEntity()) != null) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        SESSIONS.clear();
    }
}
