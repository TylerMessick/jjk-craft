package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.move.Fx;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Shrine's shared shape math (server and client both use it, so a cut lands where it is drawn).
 *
 * <p>A cut is a flat region of a plane: {@code o + s*u + t*f} with {@code |s| <= halfW} and {@code t0 <= t <= t1}.
 * {@code f} is the way the cut travels (the SpellFx aim), {@code u} the cut line across it, turned {@code roll} degrees
 * from the aim frame's right vector toward its up vector (the same frame as FxCanvas: a +Z model turned by yaw then
 * pitch). The SpellFx of a cut carries o (position), f (dir), halfW (size), t1 (len), roll and flags (style) and t0 in
 * target.x. Everything Shrine draws on terrain is where that plane meets the exposed faces of solid blocks.
 */
public final class Sr {
    private Sr() {}

    // SpellFx kinds (client draw functions in client.spell.shrine.ShrineKinds)
    public static final String CUT = "sr_cut";            // a cut plane: 1-frame flash line + grooves carved into the terrain it meets
    public static final String BODY_CUT = "sr_body_cut";  // cuts across a body (follows it): 1-frame white line, then a crimson wound line
    public static final String CLEAVE = "sr_cleave";      // the palm touch and the star of chops through the body
    public static final String WEB = "sr_web";            // the flying net of Dismantle Web and its cuts
    public static final String FUGA_DRAW = "sr_fuga_draw"; // fire in the palm, the flame bow, the drawn arrow (follows the caster)
    public static final String FUGA_ARROW = "sr_fuga_arrow"; // the arrow in flight (from pos to target)
    public static final String FUGA_BLAST = "sr_fuga_blast"; // dome explosion and scorched ground
    public static final String FIRE_FIELD = "sr_fire_field"; // the field of flames left behind
    public static final String WORLD_DRAW = "sr_world_draw"; // the hand sign glow before World-Cutting Slash
    public static final String WORLD_CUT = "sr_world_cut"; // the cut through space
    public static final String DOMAIN = "sr_domain";       // Malevolent Shrine: the shrine prop, the slash storm, the carved ground
    public static final String TAKEOVER = "sr_takeover";   // the crimson pressure on a Vessel under Takeover

    // style flags (style = roll + 360 | flag << 10)
    public static final int F_DISMANTLE = 1, F_WEB = 2, F_WORLD = 4, F_STORM = 8, F_DEEP = 16;

    public static int style(float roll, int flags) {
        return (Math.round(roll) + 360) & 1023 | flags << 10;
    }

    public static float roll(int style) {
        return (style & 1023) - 360;
    }

    public static int flags(int style) {
        return style >>> 10;
    }

    /** The aim frame of a direction, exactly as FxCanvas builds it: {right, up, fwd}. */
    public static Vec3[] frame(Vec3 dir) {
        Fx.Aim a = Fx.aim(dir);
        return frame(a.yaw(), a.pitch());
    }

    public static Vec3[] frame(float yawDeg, float pitchDeg) {
        double y = Math.toRadians(yawDeg), pt = Math.toRadians(pitchDeg);
        Vec3 right = new Vec3(Math.cos(y), 0, -Math.sin(y));
        Vec3 up = new Vec3(Math.sin(y) * Math.sin(pt), Math.cos(pt), Math.cos(y) * Math.sin(pt));
        Vec3 fwd = new Vec3(Math.sin(y) * Math.cos(pt), -Math.sin(pt), Math.cos(y) * Math.cos(pt));
        return new Vec3[]{right, up, fwd};
    }

    /** The cut line of a roll in an aim frame. */
    public static Vec3 cutLine(Vec3[] fr, float rollDeg) {
        double r = Math.toRadians(rollDeg);
        return fr[0].scale(Math.cos(r)).add(fr[1].scale(Math.sin(r))).normalize();
    }

    /** One cut region. */
    public record Cut(Vec3 o, Vec3 f, Vec3 u, double halfW, double t0, double t1) {
        public Vec3 n() {
            return f.cross(u).normalize();
        }

        public static Cut of(Vec3 o, Vec3 dir, float roll, double halfW, double t0, double t1) {
            Vec3[] fr = frame(dir);
            return new Cut(o, fr[2], cutLine(fr, roll), halfW, t0, t1);
        }

        public Vec3 at(double s, double t) {
            return o.add(u.scale(s)).add(f.scale(t));
        }

        /** True if the entity's box meets the cut (within {@code thick} of the plane and inside the region). */
        public boolean hits(Entity e, double thick) {
            AABB b = e.getBoundingBox();
            Vec3 n = n();
            double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
            for (int i = 0; i < 8; i++) {
                Vec3 c = new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
                double d = c.subtract(o).dot(n);
                min = Math.min(min, d);
                max = Math.max(max, d);
            }
            if (min > thick || max < -thick) return false;
            Vec3 rel = b.getCenter().subtract(o);
            double r = 0.5 * Math.max(b.getXsize(), Math.max(b.getYsize(), b.getZsize()));
            double s = rel.dot(u), t = rel.dot(f);
            return Math.abs(s) <= halfW + r && t >= t0 - r && t <= t1 + r;
        }

        /** Blocks the plane passes through inside the region (sampled every half block). */
        public Set<BlockPos> blocks(int cap) {
            Set<BlockPos> out = new LinkedHashSet<>();
            for (double t = t0; t <= t1 + 1e-6 && out.size() < cap; t += 0.45) {
                for (double s = -halfW; s <= halfW + 1e-6 && out.size() < cap; s += 0.45) out.add(BlockPos.containing(at(s, t)));
            }
            return out;
        }

        /** Where the body of a hit entity is crossed (the plane point nearest its centre). */
        public Vec3 crossing(Entity e) {
            Vec3 c = e.getBoundingBox().getCenter();
            Vec3 n = n();
            return c.subtract(n.scale(c.subtract(o).dot(n)));
        }
    }

    /** Small stable hash in [0, 1). */
    public static float hash(int n) {
        n = (n << 13) ^ n;
        n = n * (n * n * 15731 + 789221) + 1376312589;
        return (n & 0x7fffffff) / (float) 0x7fffffff;
    }

    /**
     * Malevolent Shrine's storm: cut k (one every {@link #STORM_EVERY} ticks from the domain's start) is a chord across
     * the domain at a golden-angle step, offset by a low-discrepancy sequence, so the ground is diced evenly instead of
     * at random. Returns {direction (flat unit), a point on it relative to the centre}.
     */
    public static Vec3[] stormChord(int k, double radius) {
        double ang = k * 2.39996323; // golden angle
        Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
        Vec3 side = new Vec3(-d.z, 0, d.x);
        double off = ((k * 0.6180339887) % 1.0 * 2 - 1) * radius * 0.82;
        return new Vec3[]{d, side.scale(off)};
    }

    public static final int STORM_EVERY = 3;
}
