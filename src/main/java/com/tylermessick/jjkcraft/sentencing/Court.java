package com.tylermessick.jjkcraft.sentencing;

import com.tylermessick.jjkcraft.sentencing.ActionLog.Entry;
import com.tylermessick.jjkcraft.sentencing.ActionLog.Kind;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The court's arithmetic (Design tab, Deadly Sentencing trial): pure functions over a defendant's record, so the
 * verdict is scored on what the logs show, not on luck. The charge read is the heaviest count on the record; the
 * severity is the whole record; the answers of the defendant and the prosecutor scale it.
 *
 * <pre>
 * score per entry: player kill 12 (provoked 6), villager kill 8 (provoked 4), iron golem kill 4 (provoked 2),
 *                  broken vow 5, 1 per 10 HP dealt to players, 1 per 5 HP dealt to villagers, 1 per 8 griefed blocks
 * defendant:  deny    x1.5 (the record contradicts it)      prosecutor: present the record   x1.0
 *             justify x0.5 if most of the charge was provoked,           demand the maximum x1.3 with a kill on the
 *                     else x1.25                                         record, else x0.7 (overreach)
 *             confess x0.75, silent x1.0                                 ask for leniency   x0.6, silent x1.0
 * verdict: score < 4 not guilty, < 20 guilty: confiscation, >= 20 guilty: death penalty
 * </pre>
 */
public final class Court {
    private Court() {}

    public enum Verdict { NOT_GUILTY, CONFISCATION, DEATH_PENALTY }

    public static final int DENY = 0, JUSTIFY = 1, CONFESS = 2, SILENT = 3;
    public static final int RECORD = 0, MAXIMUM = 1, LENIENCY = 2;
    public static final float GUILTY_AT = 4f, DEATH_AT = 20f;

    /** One count of the charge sheet: every entry of a kind, its score and how much of it was provoked. */
    public record Count(Kind kind, int entries, float amount, float provokedAmount, float score) {
        public float provokedShare() {
            return amount <= 0 ? 0 : provokedAmount / amount;
        }
    }

    public static float score(Entry e) {
        return switch (e.kind()) {
            case PLAYER_KILL -> e.provoked() ? 6f : 12f;
            case VILLAGER_KILL -> e.provoked() ? 4f : 8f;
            case GOLEM_KILL -> e.provoked() ? 2f : 4f;
            case VOW_BROKEN -> 5f;
            case HARM_PLAYER -> e.amount() / 10f;
            case HARM_VILLAGER -> e.amount() / 5f;
            case GRIEF -> e.amount() / 8f;
        };
    }

    public static List<Count> counts(List<Entry> record) {
        Map<Kind, float[]> m = new EnumMap<>(Kind.class);
        for (Entry e : record) {
            float[] a = m.computeIfAbsent(e.kind(), k -> new float[4]);
            a[0]++;
            a[1] += e.amount();
            if (e.provoked()) a[2] += e.amount();
            a[3] += score(e);
        }
        List<Count> out = new ArrayList<>();
        m.forEach((k, a) -> out.add(new Count(k, (int) a[0], a[1], a[2], a[3])));
        out.sort((x, y) -> Float.compare(y.score(), x.score()));
        return out;
    }

    /** The charge Judgeman reads: the heaviest count, or null for a clean record. */
    @Nullable
    public static Count charge(List<Entry> record) {
        List<Count> c = counts(record);
        return c.isEmpty() || c.get(0).score() <= 0 ? null : c.get(0);
    }

    public static float severity(List<Entry> record) {
        float s = 0;
        for (Entry e : record) s += score(e);
        return s;
    }

    static boolean kills(List<Entry> record) {
        for (Entry e : record) if (e.kind() == Kind.PLAYER_KILL || e.kind() == Kind.VILLAGER_KILL) return true;
        return false;
    }

    /** The final score of a trial. */
    public static float judge(List<Entry> record, int defendant, int prosecutor) {
        float s = severity(record);
        Count c = charge(record);
        if (c == null) return 0f;
        s *= switch (defendant) {
            case DENY -> 1.5f;
            case JUSTIFY -> isKill(c.kind()) && c.provokedShare() >= 0.5f ? 0.5f : 1.25f;
            case CONFESS -> 0.75f;
            default -> 1f;
        };
        s *= switch (prosecutor) {
            case MAXIMUM -> kills(record) ? 1.3f : 0.7f;
            case LENIENCY -> 0.6f;
            default -> 1f;
        };
        return s;
    }

    static boolean isKill(Kind k) {
        return k == Kind.PLAYER_KILL || k == Kind.VILLAGER_KILL || k == Kind.GOLEM_KILL;
    }

    public static Verdict verdict(float score) {
        if (score < GUILTY_AT) return Verdict.NOT_GUILTY;
        return score < DEATH_AT ? Verdict.CONFISCATION : Verdict.DEATH_PENALTY;
    }

    public static Verdict verdict(List<Entry> record, int defendant, int prosecutor) {
        return verdict(judge(record, defendant, prosecutor));
    }
}
