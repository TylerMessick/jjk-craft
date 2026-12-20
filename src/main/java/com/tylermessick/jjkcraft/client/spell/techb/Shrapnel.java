package com.tylermessick.jjkcraft.client.spell.techb;

import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Where a Collapse shrapnel block is at a given age: thrown out of the wall with its launch velocity (the shape's target),
 * under a light gravity so the break reads in slow motion, tumbling, then resting where it lands (it stops tumbling
 * and skids a little). Shrinks away over its last ticks. Deterministic per shape, so every client draws the same fall.
 */
public final class Shrapnel {
    private Shrapnel() {}

    public static final double GRAVITY = 0.032, DRAG = 0.985;

    public record State(Vec3 pos, float spin, float scale, boolean landed) {}

    public static Vec3 spinAxis(SpellFx fx) {
        return TbDraw.unit(fx.getId() * 13 + 7);
    }

    public static State at(SpellFx fx, float age) {
        Vec3 v = fx.target() == null ? Vec3.ZERO : fx.target();
        Vec3 p = fx.position();
        Level l = Minecraft.getInstance().level;
        float spinRate = 9 + TbDraw.hash(fx.getId(), 3) * 14;
        float spin = 0;
        boolean landed = false;
        int n = (int) Math.floor(age);
        float frac = age - n;
        for (int i = 0; i <= n; i++) {
            Vec3 step = landed ? v.multiply(1, 0, 1) : v;
            float k = i == n ? frac : 1;
            Vec3 next = p.add(step.scale(k));
            if (!landed && l != null && step.y < 0) {
                BlockPos b = BlockPos.containing(next.x, next.y - 0.25, next.z);
                if (!l.getBlockState(b).getCollisionShape(l, b).isEmpty()) {
                    landed = true;
                    next = new Vec3(next.x, b.getY() + 1 + 0.25 * fx.size(), next.z);
                    v = new Vec3(v.x * 0.35, 0, v.z * 0.35);
                }
            }
            p = next;
            if (i == n) break;
            if (!landed) {
                v = new Vec3(v.x * DRAG, v.y * DRAG - GRAVITY, v.z * DRAG);
                spin += spinRate;
            } else {
                v = v.scale(0.7);
                spin += spinRate * 0.15f * (float) v.length();
            }
        }
        if (!landed) spin += spinRate * frac;
        float life = Math.max(1, fx.life());
        float scale = fx.size() * Mth.clamp((life - age) / 8f, 0f, 1f);
        return new State(p, spin, scale, landed);
    }
}
