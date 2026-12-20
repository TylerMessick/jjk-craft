package com.tylermessick.jjkcraft.move.blood;

import net.minecraft.world.phys.Vec3;

/** Blood Manipulation SpellFx kinds and the orbit both sides compute (Supernova's orbs). */
public final class BmFx {
    private BmFx() {}

    /** Compressed blood between the palms (follows the caster; size = charge 0..1, len = charge ticks). */
    public static final String BALL = "bm_ball";
    /** The beam: from the shape along its aim for len blocks; size = core radius. */
    public static final String BEAM = "bm_beam";
    /** Sonic ring at the muzzle, along the beam. */
    public static final String MUZZLE = "bm_muzzle";
    /** A blood splash on a hit or a wall (dir = the way it sprays). */
    public static final String SPLASH = "bm_splash";
    /** A thick spinning blood disk; size = radius, style = 0/1 (left/right hand, spin sense). */
    public static final String DISC = "bm_disc";
    /** Flowing Red Scale on the body (follows; len = duration). */
    public static final String SCALE = "bm_scale";
    /** One Supernova orb (follows the caster; style = index, len = orbit ticks, size = orb radius, target.x = orbs). */
    public static final String ORB = "bm_orb";
    /** Shrapnel thrown out of a bursting orb; size = reach. */
    public static final String SHRAPNEL = "bm_shrapnel";

    /**
     * Where Supernova's orb {@code i} of {@code n} sits {@code t} ticks after it formed, relative to the caster's feet:
     * the ring opens from the chest to {@code r}, tilted 18 degrees and slowly turning, the orbs bobbing out of phase,
     * and in the last 6 ticks it tightens a little before the burst (the anticipation).
     */
    public static Vec3 orbit(int i, int n, float t, float r, int orbitT, float scale) {
        float open = Math.min(1f, t / 8f);
        open = 1f - (1f - open) * (1f - open);
        float tight = t > orbitT - 6 ? 1f - 0.18f * Math.min(1f, (t - (orbitT - 6)) / 6f) : 1f;
        double a = Math.PI * 2 * i / n + t * 0.16 + (t > orbitT - 6 ? (t - (orbitT - 6)) * 0.08 : 0);
        double rr = (0.55 + (r - 0.55) * open) * tight;
        double x = Math.cos(a) * rr, z = Math.sin(a) * rr;
        double y = 1.15 + Math.sin(a) * rr * 0.32 + Math.sin(t * 0.35 + i * 1.7) * 0.08;
        return new Vec3(x * scale, y * scale, z * scale);
    }
}
