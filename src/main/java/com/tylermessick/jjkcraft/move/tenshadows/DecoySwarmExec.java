package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.entity.tenshadows.ShadowRabbit;
import com.tylermessick.jjkcraft.entity.tenshadows.TsEntities;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "decoy_swarm" (Rabbit Escape): the caster's own shadow spreads under them and {@code count} rabbits burst out of it
 * over half a second, then swirl around the caster for {@code dur_t}. Every hostile mob in reach that is after the
 * caster (or after nothing) is turned onto a rabbit, every few ticks while the swarm lasts.
 */
public final class DecoySwarmExec implements MoveExecutor {
    @Override
    public void start(Ctx ctx) {
        LivingEntity c = ctx.caster();
        int count = ctx.i("count"), dur = ctx.i("dur_t");
        float radius = ctx.f("radius");
        Vec3 feet = Shadows.feet(ctx);
        RandomSource r = ctx.random();
        ctx.schedule(2, () -> Shadows.pool(ctx, feet, 2.3f, dur + 12, null, ctx.look()));
        for (int i = 0; i < count; i++) {
            float ang = (float) (i * Math.PI * 2 * 0.618034 + r.nextFloat() * 0.6);
            float rr = 0.5f + r.nextFloat() * 1.4f;
            float spin = (i & 1) == 0 ? 1 : -1;
            float phase = r.nextFloat() * 6.28f;
            int delay = 5 + (i * 10) / count;
            ctx.schedule(delay, () -> {
                Vec3 at = Fx.surface(ctx.level(), feet.add(Math.cos(ang) * rr, 0.6, Math.sin(ang) * rr));
                float yaw = Shadows.yaw(new Vec3(Math.cos(ang), 0, Math.sin(ang)));
                Shadows.spawn(ctx, TsEntities.SHADOW_RABBIT.get(), at, yaw, dur - (delay - 5), 1, s -> s.configure(spin, radius, phase, yaw));
            });
        }
        // decoys: hostile mobs drop the caster for a rabbit
        ctx.repeat(4, (dur + 10) / 4, k -> lure(ctx, radius * 2.2));
        ctx.sound("travel", c.position(), 0.9f, 1.3f);
    }

    private static void lure(Ctx ctx, double reach) {
        LivingEntity c = ctx.caster();
        List<ShadowRabbit> rabbits = Shadows.live(ctx, ShadowRabbit.class);
        if (rabbits.isEmpty()) return;
        for (Mob m : ctx.level().getEntitiesOfClass(Mob.class, c.getBoundingBox().inflate(reach), x -> x instanceof Enemy && x.isAlive())) {
            if (m instanceof Warden) continue;
            LivingEntity t = m.getTarget();
            if (t == null || t == c || (t instanceof com.tylermessick.jjkcraft.entity.tenshadows.Shikigami s && s.isAlliedTo(c) && !(t instanceof ShadowRabbit))) {
                ShadowRabbit pick = rabbits.get(Math.floorMod(m.getId() * 7 + (int) (ctx.level().getGameTime() / 40), rabbits.size()));
                m.setTarget(pick);
            }
        }
    }

    @Override
    public boolean tick(Ctx ctx) {
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
