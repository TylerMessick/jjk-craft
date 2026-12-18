package com.tylermessick.jjkcraft.client.cast;

import com.tylermessick.jjkcraft.client.handsign.HandSigns;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.net.S2CCastEnd;
import com.tylermessick.jjkcraft.net.S2CCastRejected;
import com.tylermessick.jjkcraft.net.S2CCastStart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Client side of the cast payloads: starts hand signs for any caster, keeps the local player's cast and toggle state
 * for the technique bar, and plays the fizzle (sound + red slot flash) on a rejection. Client only.
 */
public final class CastClient {
    private CastClient() {}

    /** Ticks the slot flashes red after a rejection. */
    public static final int FIZZLE_T = 10;

    public record Fizzle(long until, CastPipeline.Reject reason) {}

    private static final Map<String, Fizzle> FIZZLES = new HashMap<>();
    /** Every move the local player started casting this session, and every refusal (smoke scene checks these). */
    public static final Set<String> STARTED = new HashSet<>();
    public static final java.util.List<String> REJECTED = new java.util.ArrayList<>();
    public static int startedCount;
    public static @Nullable String lastStarted;
    public static boolean lastHold;
    private static final Set<String> TOGGLES = new HashSet<>();
    private static @Nullable String castingMove;
    private static long castStart;
    private static boolean castHold;

    static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static void onStart(S2CCastStart p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        MoveDef m = Moves.get(mc.level.registryAccess(), p.moveId()).orElse(null);
        if (m == null) return;
        m.anim().handSign().ifPresent(sign -> HandSigns.start(p.caster(), sign, p.seed()));
        if (mc.player != null && p.caster() == mc.player.getId()) {
            STARTED.add(m.id());
            startedCount++;
            lastStarted = m.id();
            lastHold = p.hold();
            if (p.toggle()) {
                TOGGLES.add(m.id());
            } else {
                castingMove = m.id();
                castStart = now();
                castHold = p.hold();
            }
        }
    }

    public static void onEnd(S2CCastEnd p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.reason() == S2CCastEnd.INTERRUPTED || p.reason() == S2CCastEnd.CLEANUP) HandSigns.stop(p.caster());
        if (mc.player == null || p.caster() != mc.player.getId()) return;
        TOGGLES.remove(p.moveId());
        if (p.moveId().equals(castingMove)) castingMove = null;
    }

    public static void onRejected(S2CCastRejected p) {
        CastPipeline.Reject[] all = CastPipeline.Reject.values();
        CastPipeline.Reject r = p.reason() >= 0 && p.reason() < all.length ? all[p.reason()] : CastPipeline.Reject.UNKNOWN;
        FIZZLES.put(p.slot(), new Fizzle(now() + FIZZLE_T, r));
        REJECTED.add(p.slot() + ":" + p.moveId() + ":" + r);
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.FIRE_EXTINGUISH, 1.9f, 0.18f));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, 0.25f));
    }

    @Nullable
    public static Fizzle fizzle(String slot) {
        Fizzle f = FIZZLES.get(slot);
        return f != null && f.until() > now() ? f : null;
    }

    public static boolean toggleOn(String moveId) {
        return TOGGLES.contains(moveId);
    }

    @Nullable
    public static String casting() {
        return castingMove;
    }

    public static long castStart() {
        return castStart;
    }

    public static boolean castHold() {
        return castHold;
    }

    public static void clear() {
        FIZZLES.clear();
        TOGGLES.clear();
        castingMove = null;
        HandSigns.clear();
    }
}
