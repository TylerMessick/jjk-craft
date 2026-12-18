package com.tylermessick.jjkcraft.client.domain;

import com.tylermessick.jjkcraft.client.input.Keys;
import com.tylermessick.jjkcraft.net.S2CClashState;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/**
 * The Domain Clash this client's player is a caster in, from S2C_ClashState. Keeps a per-beat history (who scored or
 * missed which beat) for the ClashBar, and the result for a moment after the clash ends.
 */
public final class ClientClash {
    private ClientClash() {}

    public static final int NONE = 0, SIDE_A = 1, SIDE_B = 2;
    /** Per beat (1..beats): bit 1 A clean, bit 2 B clean, bit 4 A miss, bit 8 B miss. */
    public static final int[] BEAT_MARKS = new int[32];

    private static @Nullable S2CClashState state;
    /** Client game time the latest state arrived, and when the result arrived. */
    public static long receivedAt, endedAt;
    /** Client game time of the latest clean / missed press of each side, for flashes. */
    public static long aCleanAt = -100, bCleanAt = -100, aMissAt = -100, bMissAt = -100;
    /** Every clash result this client saw, for the smoke log and the two-client check: "id:winner:bar". */
    public static final java.util.List<String> RESULTS = new java.util.ArrayList<>();

    @Nullable
    public static S2CClashState state() {
        return state;
    }

    static long clientNow() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static void apply(S2CClashState p) {
        long now = clientNow();
        boolean fresh = state == null || state.clashId() != p.clashId();
        if (fresh) {
            java.util.Arrays.fill(BEAT_MARKS, 0);
            endedAt = 0;
        }
        if (!fresh) {
            if (p.lastA() != state.lastA()) mark(p.lastA(), true, now);
            if (p.lastB() != state.lastB()) mark(p.lastB(), false, now);
        } else {
            if (p.lastA() != 0) mark(p.lastA(), true, now);
            if (p.lastB() != 0) mark(p.lastB(), false, now);
        }
        if (p.winner() >= 0 && (state == null || state.winner() < 0 || fresh)) {
            endedAt = now;
            String r = p.clashId() + ":" + (p.winner() == 0 ? "A" : p.winner() == 1 ? "B" : "TIE") + ":" + Math.round(p.bar());
            RESULTS.add(r);
            if (com.tylermessick.jjkcraft.client.twoclient.TwoClient.active()) {
                Minecraft mc = Minecraft.getInstance();
                net.minecraft.world.entity.Entity w = p.winner() == 2 || mc.level == null ? null : mc.level.getEntity(p.winner() == 0 ? p.aCaster() : p.bCaster());
                com.tylermessick.jjkcraft.client.twoclient.TwoClient.sync("clash.result",
                        p.winner() == 2 ? "tie" : w instanceof net.minecraft.world.entity.player.Player pl ? pl.getGameProfile().getName() : "unseen");
            }
            com.tylermessick.jjkcraft.JjkCraft.LOG.info("CLASH result {} (side {})", r, side(p) == SIDE_A ? "A" : side(p) == SIDE_B ? "B" : "-");
        }
        state = p;
        receivedAt = now;
    }

    private static void mark(int last, boolean a, long now) {
        if (last == 0) return;
        int k = Math.abs(last);
        if (k >= BEAT_MARKS.length) return;
        if (last > 0) {
            BEAT_MARKS[k] |= a ? 1 : 2;
            if (a) aCleanAt = now;
            else bCleanAt = now;
        } else {
            BEAT_MARKS[k] |= a ? 4 : 8;
            if (a) aMissAt = now;
            else bMissAt = now;
        }
    }

    /** True while a clash runs or its result is still shown. */
    public static boolean showing() {
        if (state == null) return false;
        if (state.winner() < 0) return clientNow() - receivedAt < 200; // a lost connection never leaves it up for good
        return clientNow() - endedAt < com.tylermessick.jjkcraft.domain.Clash.SHOW_RESULT_T + 10;
    }

    /** True while the clash is undecided. */
    public static boolean running() {
        return state != null && state.winner() < 0 && clientNow() - receivedAt < 200;
    }

    public static int side(S2CClashState p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || p == null) return NONE;
        if (p.aCaster() == mc.player.getId()) return SIDE_A;
        if (p.bCaster() == mc.player.getId()) return SIDE_B;
        return NONE;
    }

    public static int mySide() {
        return state == null ? NONE : side(state);
    }

    /** Estimated server ticks since the clash started (fractional, for smooth pulses). */
    public static float elapsed(float partial) {
        if (state == null) return 0;
        return Keys.serverTickEstimate() + partial - state.startTick();
    }

    public static void clear() {
        state = null;
        java.util.Arrays.fill(BEAT_MARKS, 0);
    }
}
