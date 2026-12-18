package com.tylermessick.jjkcraft.move.boogie;

import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Fake Clap (executor "fake_clap"): the same clap, sound and hand flash as a swap, and no swap. Mobs within
 * {@code range} that are fighting the caster (or anyone near) hop aside as if a swap were coming and lose their footing
 * for {@code flinch_t} ticks.
 */
final class FakeClap implements MoveExecutor {
    private boolean done;

    @Override
    public void start(Ctx ctx) {
        ctx.fx(BwFx.CLAP).follow(ctx.caster()).dir(ctx.look()).life(9).spawn();
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.pastContact()) return true;
        done = true;
        ctx.sound("impact", ctx.caster().getEyePosition(), 0.9f, 1.0f);
        if (!ctx.b("mob_dodge")) return false;
        LivingEntity c = ctx.caster();
        double speed = ctx.f("dodge_speed");
        for (LivingEntity e : ctx.around(c.position(), ctx.f("range"))) {
            if (!(e instanceof Mob m)) continue;
            LivingEntity tg = m.getTarget();
            if (tg != c && (tg == null || tg.distanceTo(c) > 8)) continue;
            Vec3 to = c.position().subtract(m.position());
            Vec3 side = new Vec3(-to.z, 0, to.x);
            if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
            side = side.normalize().scale((ctx.random().nextBoolean() ? 1 : -1) * speed);
            m.setDeltaMovement(side.x, m.onGround() ? 0.36 : m.getDeltaMovement().y, side.z);
            m.hurtMarked = true;
            m.getNavigation().stop();
            m.setLastHurtByMob(null);
            com.tylermessick.jjkcraft.combat.Freeze.hold(m, ctx.level().getGameTime() + ctx.i("flinch_t"),
                    com.tylermessick.jjkcraft.combat.Freeze.Kind.STAGGER);
        }
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
