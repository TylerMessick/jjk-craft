package com.tylermessick.jjkcraft.move.limitless;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.TerrainChange;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * pull_field: Blue and Maximum Blue.
 * <ul>
 * <li>Blue tap: at the clip's contact the caster folds space and blinks {@code blink_distance} blocks along the look,
 *     onto the nearest safe footing.</li>
 * <li>Blue hold: a singularity {@code range} blocks ahead for {@code hold_t}; while the key is held it follows the
 *     look. It drags mobs, items and loose terrain in ({@code radius}, {@code pull_strength}), {@code dps} damage.</li>
 * <li>Maximum Blue (tag "maximum"): a well on the ground under the look point, its core {@code lift} blocks up. For
 *     {@code dur_t} everything within {@code radius} is lifted and churned round the core in a column and crushed.</li>
 * </ul>
 * Lifted terrain goes through TerrainChange in the server's technique_block_damage mode (claims respected), and comes
 * back as "lm_debris" shapes the client draws as real blocks.
 */
final class PullField implements MoveExecutor {
    private boolean maximum, blink, done;
    private Field field;
    private SpellFx core;

    @Override
    public void start(Ctx ctx) {
        maximum = ctx.move().tags().contains("maximum");
        blink = !maximum && !ctx.hold() && "blink".equals(ctx.params().s("tap", "blink"));
        if (!maximum && !blink) {
            field = new Field(ctx, holdPoint(ctx, ctx.look()), false);
            field.spawnShape(ctx.params().i("hold_t", 60));
        }
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (blink) {
            if (!ctx.pastContact()) return true;
            blink(ctx);
            return false;
        }
        if (maximum) {
            if (!ctx.pastContact()) return true;
            Vec3 ground = Fx.surface(ctx.level(), Fx.rayEnd(ctx.caster(), ctx.look(), ctx.params().f("range", 12f)).add(0, 0.5, 0));
            field = new Field(ctx, ground, true);
            int dur = ctx.params().i("dur_t", 100);
            field.spawnShape(dur);
            ctx.sound("travel", ground.add(0, 2, 0), 1.2f, 0.8f);
            ctx.repeat(1, dur, i -> field.tick(i));
            return false;
        }
        // Blue hold: steer while the key is held, then the field lives out its time on its own
        int holdT = ctx.params().i("hold_t", 60);
        int t = ctx.activeTicks();
        if (!ctx.released() && ctx.caster().isAlive()) field.steer(holdPoint(ctx, ctx.caster().getLookAngle()));
        field.tick(t);
        if (ctx.released() || t + 1 >= holdT) {
            int left = holdT - t - 1;
            if (left > 0) ctx.repeat(1, left, i -> field.tick(t + 1 + i));
            return false;
        }
        return true;
    }

    private static Vec3 holdPoint(Ctx ctx, Vec3 look) {
        float range = ctx.params().f("range", 12f);
        Vec3 end = Fx.rayEnd(ctx.caster(), look, range);
        Vec3 eye = ctx.caster().getEyePosition();
        double d = end.distanceTo(eye);
        return eye.add(look.normalize().scale(Math.max(1.5, d - 0.8)));
    }

    // ---------------------------------------------------------------- blink

    private void blink(Ctx ctx) {
        LivingEntity c = ctx.caster();
        ServerLevel level = ctx.level();
        float dist = ctx.params().f("blink_distance", 8f);
        Vec3 look = ctx.look();
        Vec3 from = c.position();
        Vec3 eye = c.getEyePosition();
        Vec3 hit = Fx.rayEnd(c, look, dist);
        double reach = Math.max(0, hit.distanceTo(eye) - 0.4);
        Vec3 wantedEye = eye.add(look.scale(reach));
        Vec3 wanted = wantedEye.subtract(0, c.getEyeHeight(), 0);
        Vec3 to = Lm.safeSpot(level, c, from, wanted, ctx.params().f("max_drop", 4f));
        if (to == null) to = from;
        Vec3 mid = c.getBoundingBox().getCenter();
        // the fold: space pinches where the caster was and lets go where they appear
        ctx.fx("blue_fold").at(mid).dir(to.subtract(from).lengthSqr() < 1e-4 ? look : to.subtract(from))
                .target(to.add(0, c.getBbHeight() * 0.5, 0)).size(1f).life(12).spawn();
        Fx.teleport(c, to);
        c.setDeltaMovement(Vec3.ZERO);
        c.hurtMarked = true;
        ctx.sound("impact", to.add(0, 1, 0), 0.8f, 1.2f);
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (field != null && reason != StopReason.CLEANUP) field.finishSoon();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }

    // ---------------------------------------------------------------- the field

    static final class Field {
        final Ctx ctx;
        final boolean maximum;
        final float radius, strength, dps, lift, swirl, liftHardness;
        final int debrisMax, debrisEvery, hitEvery, dur;
        Vec3 center;          // the core (for Maximum Blue: ground + lift)
        Vec3 ground;          // Maximum Blue: the well's ground point
        SpellFx shape;
        final List<SpellFx> debris = new ArrayList<>();
        final Set<BlockPos> lifted = new HashSet<>();
        int stopAt = -1;

        Field(Ctx ctx, Vec3 at, boolean maximum) {
            this.ctx = ctx;
            this.maximum = maximum;
            var p = ctx.params();
            radius = p.f("radius", maximum ? 6f : 5f);
            strength = p.f("pull_strength", maximum ? 0.5f : 0.35f);
            dps = p.f("dps", maximum ? 6f : 4f);
            lift = maximum ? p.f("lift", 4f) : 0f;
            swirl = p.f("swirl", maximum ? 0.55f : 0.35f);
            liftHardness = p.f("lift_hardness", 0.8f);
            debrisMax = "loose".equals(p.s("lift_blocks", "loose")) ? p.i("debris_max", maximum ? 26 : 10) : 0;
            debrisEvery = Math.max(1, p.i("debris_every_t", maximum ? 2 : 3));
            hitEvery = Math.max(1, p.i("hit_every_t", 5));
            dur = maximum ? p.i("dur_t", 100) : p.i("hold_t", 60);
            ground = at;
            center = maximum ? at.add(0, lift, 0) : at;
        }

        void spawnShape(int life) {
            if (maximum) {
                shape = ctx.fx("maximum_blue").at(ground).size(radius).len(lift).life(life + 2).dir(ctx.look()).spawn();
            } else {
                shape = ctx.fx("blue_core").at(center).size(1f).len(radius).life(life + 2).dir(ctx.look()).spawn();
            }
        }

        void steer(Vec3 want) {
            Vec3 d = want.subtract(center);
            double max = 0.6;
            if (d.length() > max) d = d.normalize().scale(max);
            center = center.add(d);
            if (shape != null && !shape.isRemoved()) shape.setPos(center);
            for (SpellFx f : debris) if (!f.isRemoved()) f.setTarget(center);
        }

        void finishSoon() {}

        void tick(int t) {
            ServerLevel level = ctx.level();
            LivingEntity caster = ctx.caster();
            float ramp = Mth.clamp((t + 1) / 6f, 0f, 1f);
            float endFade = t >= dur - 6 ? Math.max(0f, (dur - t) / 6f) : 1f;
            boolean hitTick = t % hitEvery == hitEvery - 1;
            AABB box = new AABB(center, center).inflate(radius + (maximum ? lift : 0) + 1);
            int i = 0;
            for (Entity e : level.getEntities(caster, box, Field::pullable)) {
                Vec3 ec = e.getBoundingBox().getCenter();
                Vec3 ref = maximum ? new Vec3(ground.x, Math.max(ground.y, Math.min(ec.y, center.y)), ground.z) : center;
                double dist = ec.distanceTo(ref);
                if (maximum ? horizontal(ec, ground) > radius || ec.y < ground.y - 2 || ec.y > center.y + 3 : dist > radius) continue;
                Vec3 target = maximum ? columnSlot(e, t) : holdSlot(e, t);
                Vec3 to = target.subtract(ec);
                double len = to.length();
                Vec3 dir = len < 1e-4 ? Vec3.ZERO : to.scale(1 / len);
                Vec3 tangent = new Vec3(-dir.z, 0, dir.x).scale(swirl * strength);
                double pullK = maximum ? 0.18 : (0.5 + 0.5 * (1 - Math.min(1, dist / radius)));
                Vec3 pull = maximum ? to.scale(pullK).add(tangent.scale(0.6))
                        : dir.scale(strength * pullK * Math.min(1, len)).add(tangent.scale(Math.min(1, len)));
                double cap = maximum ? 0.7 : 0.9;
                if (pull.length() > cap) pull = pull.normalize().scale(cap);
                Vec3 v = e.getDeltaMovement().scale(maximum ? 0.5 : 0.6).add(pull.scale(ramp * endFade));
                if (maximum) v = v.add(0, 0.08 * endFade, 0); // hold them up against gravity
                e.setDeltaMovement(v);
                e.hurtMarked = true;
                e.resetFallDistance();
                if (e instanceof LivingEntity le && hitTick && t > 2) ctx.hit(le, dps * hitEvery / 20f);
                i++;
            }
            if (debrisMax > 0 && t % debrisEvery == 0 && debris.size() < debrisMax && t < dur - 12) liftBlock(t);
            debris.removeIf(SpellFx::isRemoved);
            if (!maximum && t % 20 == 10) ctx.sound("travel", center, 0.8f, 1.1f);
            if (maximum && t % 30 == 15) ctx.sound("travel", center, 1.0f, 0.8f);
            if (t == dur - 1) {
                ctx.sound("impact", center, maximum ? 1.4f : 1f, maximum ? 0.7f : 1f);
                if (!maximum) for (Entity e : level.getEntities(caster, new AABB(center, center).inflate(radius), Field::pullable))
                    e.setDeltaMovement(e.getDeltaMovement().scale(0.2));
            }
        }

        /**
         * Where entity e churns in the Maximum Blue column: round the axis in a band below the core, on a funnel that is
         * wider lower down, all turning the same way as the shape's spiral arms and the debris (inner rings faster).
         */
        private Vec3 columnSlot(Entity e, int t) {
            int h = e.getId() * 7919;
            double band = 0.5 + ((h >>> 3) & 7) / 7.0;              // 0.5 .. 1.5
            double r = 0.9 + band * 1.2;                            // 1.5 .. 2.7
            double a = ((h >>> 11) & 255) / 255.0 * Math.PI * 2 + t * (0.15 + 0.3 / r);
            double y = ground.y + lift - band + Math.sin(t * 0.21 + h) * 0.35 - e.getBbHeight() * 0.3;
            return new Vec3(ground.x + Math.cos(a) * r, y, ground.z + Math.sin(a) * r);
        }

        /**
         * Where entity e churns round Blue's pull point: a ring just outside the orb's shell and a little below it, turning
         * the way the inward spiral arms turn, so dragged bodies swirl round the core instead of covering it.
         */
        private Vec3 holdSlot(Entity e, int t) {
            int h = e.getId() * 7919;
            double r = 1.5 + e.getBbWidth() * 0.5 + ((h >>> 5) & 3) * 0.15;
            double a = ((h >>> 11) & 255) / 255.0 * Math.PI * 2 + t * 0.22;
            double y = center.y - 0.5 - e.getBbHeight() * 0.2 + Math.sin(t * 0.3 + h) * 0.25;
            return new Vec3(center.x + Math.cos(a) * r, y, center.z + Math.sin(a) * r);
        }

        private void liftBlock(int t) {
            ServerLevel level = ctx.level();
            var rnd = ctx.random();
            for (int tries = 0; tries < 6; tries++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double rr = Math.sqrt(rnd.nextDouble()) * radius * (maximum ? 0.95 : 0.85);
                Vec3 base = maximum ? ground : center;
                Vec3 probe = new Vec3(base.x + Math.cos(a) * rr, (maximum ? ground.y : center.y) + 1.0, base.z + Math.sin(a) * rr);
                Vec3 top = Fx.surface(level, probe);
                if (top.distanceTo(probe) > (maximum ? 4 : radius + 1)) continue;
                if (!maximum && top.distanceTo(center) > radius + 0.5) continue;
                BlockPos bp = BlockPos.containing(top.x, top.y - 0.5, top.z);
                if (lifted.contains(bp)) continue;
                BlockState s = level.getBlockState(bp);
                if (!Lm.loose(level, bp, s, liftHardness)) continue;
                List<BlockPos> take = new ArrayList<>();
                List<BlockState> states = new ArrayList<>();
                BlockPos above = bp.above();
                BlockState sa = level.getBlockState(above);
                if (!sa.isAir() && Lm.loose(level, above, sa, liftHardness)) { take.add(above); states.add(sa); }
                take.add(bp);
                states.add(s);
                int changed = TerrainChange.apply(level, take, TerrainChange.Mode.config(), ctx.caster(), liftHardness);
                if (changed <= 0) return;
                lifted.addAll(take);
                int life = dur - t + 4;
                for (int k = 0; k < take.size() && debris.size() < debrisMax; k++) {
                    float scale = 0.32f + rnd.nextFloat() * 0.22f;
                    if (maximum) scale += 0.08f;
                    debris.add(Debris.spawn(level, ctx.caster(), take.get(k), states.get(k), maximum ? Debris.COLUMN : Debris.ORBIT,
                            maximum ? ground.add(0, lift, 0) : center, scale, life));
                }
                return;
            }
        }

        static double horizontal(Vec3 a, Vec3 b) {
            double dx = a.x - b.x, dz = a.z - b.z;
            return Math.sqrt(dx * dx + dz * dz);
        }

        static boolean pullable(Entity e) {
            if (e instanceof SpellFx || !e.isAlive() || e.isSpectator()) return false;
            if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
            if (com.tylermessick.jjkcraft.domain.Counters.nullifies(e)) return false; // Domain Amplification
            return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof ExperienceOrb
                    || e instanceof FallingBlockEntity || e instanceof Projectile;
        }
    }
}
