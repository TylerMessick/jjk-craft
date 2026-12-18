package com.tylermessick.jjkcraft.domain.content;

import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.data.DomainDef;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The domain core's single call for a Domain Expansion's look: plays the domain's expansion cinematic
 * (def.cinematic, e.g. jjkcraft:domain_unlimited_void) through the Cinematic Lock, FULL or SHORT by the usual rules
 * (any other player in it = SHORT, capped at 50 t). Every client near the caster then plays the hand sign, the camera
 * beats, the barrier/ink cue, the black frames and the title card on its own.
 *
 * <pre>{@code
 * // at CASTING (after the hold-G check passes), with everyone in barrier radius:
 * DomainFx.playExpansion(def, caster, occupants, () -> { teleportAll(); setPhase(BUILDING); }, () -> setPhase(ACTIVE));
 * }</pre>
 * {@code teleport} runs once at the cinematic's impact mark (Unlimited Void 1.6 s, the black frames and title; in SHORT
 * 0.5 s in; at once when cinematics are off or the file is missing): move everyone into the instance there. Players who
 * are still in the lock are re-held where they now stand, so the lock never pulls them back to their old coordinates.
 * {@code release} runs once when the lock lets everyone go. The domain core spawns the barrier entity itself; the
 * barrier's own BUILDING look (ink closing from the ground up over 1 s) is drawn from its synced phase.
 */
public final class DomainFx {
    private DomainFx() {}

    /** Returns the running cinematic, or null when it played instantly (teleport and release have then already run). */
    @Nullable
    public static CinematicLock.Active playExpansion(DomainDef def, LivingEntity caster, List<? extends Entity> occupants,
                                                    Runnable teleport, Runnable release) {
        String id = def.cinematic().orElse(null);
        if (id == null) {
            teleport.run();
            release.run();
            return null;
        }
        List<Entity> targets = new ArrayList<>(occupants);
        CinematicLock.Active[] self = new CinematicLock.Active[1];
        CinematicLock.Active a = CinematicLock.begin(id, caster, targets, () -> {
            teleport.run();
            CinematicLock.Active run = self[0];
            if (run == null) return;
            long until = run.start + run.endAt + 10;
            for (Entity p : run.participants) {
                if (p.isRemoved() || !Freeze.isLocked(p)) continue;
                Freeze.release(p);
                Freeze.hold(p, until, Freeze.Kind.CINEMATIC);
            }
        }, release);
        self[0] = a;
        return a;
    }

    /** Ticks from the start of the played range to the teleport (impact mark), for a core that wants to know ahead. */
    public static int teleportTick(DomainDef def, boolean shortMode) {
        return def.cinematic().flatMap(com.tylermessick.jjkcraft.cinematic.CinematicData::get)
                .map(d -> d.impactTick(shortMode)).orElse(0);
    }
}
