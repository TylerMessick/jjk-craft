package com.tylermessick.jjkcraft.entity.curse.high;

import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registers the Grade 2, Grade 1 and Special curse behaviours by their data's "ai" (= the curse id), and keeps a small
 * record of what each did (spawned / attacked / phase / died) that the smoke scene and the GameTests read.
 */
public final class HighCurses {
    private HighCurses() {}

    public static final Map<String, HighCurse> ALL = new LinkedHashMap<>();
    /** "id event" strings seen since start (server side). */
    public static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

    public static void register() {
        for (HighCurse c : new HighCurse[]{
                new HighG2.Smile(), new HighG2.Weeper(), new HighG2.Centipede(), new HighG2.WellMouth(), new HighG2.DollChoir(), new HighG2.FogTailor(),
                new HighG1.PrismSerpent(), new HighG1.TunnelMaw(), new HighG1.HangingShrine(), new HighG1.CrowdOfHands(), new HighG1.KilnFather(), new HighG1.OrchardWidow(),
                new HighSp.GraveBloom(), new HighSp.Herald(), new HighSp.Conductor(), new HighSp.VeilKeeper(), new HighSp.Wanderer()}) {
            ALL.put(c.id, c);
            CurseBehaviors.register(c.id, c);
        }
    }

    static void note(String id, String what) {
        SEEN.add(id + " " + what);
    }

    /** The Smile Curse's step behind its target, now (smoke scene / tests). */
    public static boolean blink(CurseEntity e) {
        return ALL.get(e.curseId()) instanceof HighG2.Smile sm && sm.blinkNow(e);
    }

    /** Forces an attack (smoke scene / tests). */
    public static boolean force(CurseEntity e, String atk) {
        HighCurse c = ALL.get(e.curseId());
        if (c == null) return false;
        c.force(e, atk);
        return true;
    }
}
