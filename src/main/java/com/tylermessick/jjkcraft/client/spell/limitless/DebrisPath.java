package com.tylermessick.jjkcraft.client.spell.limitless;

import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.limitless.LmDraw.*;

/**
 * Where a "lm_debris" block is at a given age, as an offset from the shape's spawn point (the block it was torn from).
 * Computed the same on every client from the shape's id, so the server sends one spawn per block and nothing more.
 * Modes (len): 0 ORBIT round a Blue core, 1 COLUMN a vortex funnel round Maximum Blue's axis, 2/3 FLING thrown and dissolving,
 * 4 SKID kicked off the ground by Red's impact, skidding out along the terrain.
 */
public final class DebrisPath {
    private DebrisPath() {}

    public static final int ORBIT = 0, COLUMN = 1, FLING = 2, FLING_PURPLE = 3, SKID = 4;

    public static int mode(SpellFx fx) {
        return Math.round(fx.len());
    }

    /** Offset from the spawn point at {@code age} ticks. */
    public static Vec3 offset(SpellFx fx, Vec3 spawn, float age) {
        int id = fx.getId();
        Vec3 tgt = fx.target();
        if (tgt == null) tgt = spawn.add(0, 2, 0);
        int life = Math.max(1, fx.life());
        switch (mode(fx)) {
            case ORBIT -> {
                Vec3 n = unit(id * 31 + 7);
                if (Math.abs(n.y) > 0.85) n = new Vec3(n.x + 0.6, n.y * 0.4, n.z).normalize();
                Vec3[] b = basis(n);
                float r = 0.75f + hash(id, 3) * 1.0f;
                float crush = clamp01((life - age) / 8f);
                r *= 0.15f + 0.85f * crush;
                float w = (0.42f - r * 0.08f) * (hash(id, 4) < 0.5f ? 1 : -1);
                double a = hash(id, 5) * Mth.TWO_PI + age * w;
                Vec3 orbit = tgt.add(b[0].scale(Math.cos(a) * r)).add(b[1].scale(Math.sin(a) * r));
                float in = smooth(age / 14f);
                Vec3 p = spawn.lerp(orbit, in).add(0, Mth.sin(in * Mth.PI) * 1.1f, 0);
                return p.subtract(spawn);
            }
            case COLUMN -> {
                // a vortex: every block turns the same way as the shape's spiral arms and the caught mobs, in a funnel
                // that is wider lower down, the inner rings turning faster
                float band = 0.5f + hash(id, 4) * 1.9f;
                float r = 1.0f + band * 0.85f;
                float crush = clamp01((life - age) / 10f);
                double a = hash(id, 5) * Mth.TWO_PI + age * (0.15f + 0.35f / r) + (1 - crush) * 2.5f;
                float y = (float) tgt.y - band + Mth.sin(age * 0.19f + id) * 0.25f;
                r *= 0.1f + 0.9f * crush;
                y = Mth.lerp(1 - crush, y, (float) tgt.y);
                Vec3 col = new Vec3(tgt.x + Math.cos(a) * r, y, tgt.z + Math.sin(a) * r);
                float in = smooth(age / 18f);
                // rise in a spiral from where it was torn out
                double a0 = Math.atan2(spawn.z - tgt.z, spawn.x - tgt.x);
                double r0 = Math.hypot(spawn.x - tgt.x, spawn.z - tgt.z);
                double aa = Mth.lerp(in, a0, a0 + 2.2);
                double rr = Mth.lerp(in, r0, r);
                Vec3 rise = new Vec3(tgt.x + Math.cos(aa) * rr, Mth.lerp(in, spawn.y, y), tgt.z + Math.sin(aa) * rr);
                return (in >= 1 ? col : rise.lerp(col, in * in)).subtract(spawn);
            }
            case SKID -> {
                // target holds the launch velocity; heavy drag, gravity 0.06, never below the terrain under it, so it
                // hops once and skids out over the ground, up and down slopes
                Vec3 v = tgt;
                float drag = 0.88f;
                double k = (1 - Math.pow(drag, age)) / (1 - drag);
                double x = v.x * k, z = v.z * k, y = v.y * k - 0.03 * age * age;
                double floor = com.tylermessick.jjkcraft.client.spell.Terrain.groundY(id, spawn.x + x, spawn.z + z, spawn.y + 1)
                        - spawn.y + scale(fx, age) * 0.5;
                return new Vec3(x, Math.max(y, floor), z);
            }
            default -> {
                // target holds the launch velocity (blocks/tick); light drag, gravity 0.045
                Vec3 v = tgt;
                float drag = 0.96f;
                double k = (1 - Math.pow(drag, age)) / (1 - drag);
                return new Vec3(v.x * k, v.y * k - 0.0225 * age * age, v.z * k);
            }
        }
    }

    /** Block scale at {@code age}: pops in, and shrinks as it is crushed (Blue) or dissolves (FLING). */
    public static float scale(SpellFx fx, float age) {
        float s = fx.size();
        int life = Math.max(1, fx.life());
        float in = clamp01(age / 3f);
        return switch (mode(fx)) {
            case ORBIT -> s * in * (0.2f + 0.8f * clamp01((life - age) / 8f));
            case COLUMN -> s * in * (0.2f + 0.8f * clamp01((life - age) / 10f));
            default -> s * in * clamp01((life - age) / (life * 0.45f));
        };
    }

    /** Tumble: axis and angle (degrees). */
    public static Vec3 spinAxis(SpellFx fx) {
        return unit(fx.getId() * 13 + 1);
    }

    public static float spinDeg(SpellFx fx, float age) {
        float speed = mode(fx) >= FLING ? 22f : 9f;
        return age * speed * (0.6f + hash(fx.getId(), 9)) + hash(fx.getId(), 10) * 360f;
    }
}
