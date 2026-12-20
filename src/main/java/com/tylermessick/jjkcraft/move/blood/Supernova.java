package com.tylermessick.jjkcraft.move.blood;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Supernova (executor "orbit_burst"). The arms open wide and {@code orbs} balls of blood form at the chest, open into a
 * tilted ring around the body and circle for {@code orbit_t} ticks (bm_orb, both sides place them with
 * {@link BmFx#orbit}); the ring tightens for the last beat, then every orb bursts into shrapnel (bm_shrapnel). Each orb
 * hits every body within {@code radius} of it once for {@code damage}, so a target hugging the caster takes most of them.
 */
final class Supernova implements MoveExecutor {
    private final List<SpellFx> orbs = new ArrayList<>();
    private int formed = -1;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (formed < 0) {
            if (!ctx.pastContact()) return true;
            formed = ctx.activeTicks();
            LivingEntity c = ctx.caster();
            int n = ctx.i("orbs");
            for (int i = 0; i < n; i++) {
                orbs.add(ctx.fx(BmFx.ORB).follow(c).style(i).len(ctx.i("orbit_t")).size(0.34f * c.getScale())
                        .target(new Vec3(n, ctx.f("orbit_r"), 0)).life(ctx.i("orbit_t") + 4).spawn());
            }
            ctx.sound("travel", c.position().add(0, 1.2, 0), 1f, 1f);
            return true;
        }
        int t = ctx.activeTicks() - formed;
        if (t < ctx.i("orbit_t")) return true;
        burst(ctx);
        return false;
    }

    private void burst(Ctx ctx) {
        LivingEntity c = ctx.caster();
        int n = ctx.i("orbs");
        float r = ctx.f("radius"), dmg = ctx.f("damage");
        for (int i = 0; i < n; i++) {
            Vec3 p = c.position().add(BmFx.orbit(i, n, ctx.i("orbit_t"), ctx.f("orbit_r"), ctx.i("orbit_t"), c.getScale()));
            Vec3 out = p.subtract(c.position().add(0, 1.1, 0));
            ctx.fx(BmFx.SHRAPNEL).at(p).dir(out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out).size(r).style(i).life(16).spawn();
            for (LivingEntity t : ctx.around(p, r)) {
                ctx.hit(t, dmg);
                Vec3 push = t.position().subtract(c.position()).multiply(1, 0, 1);
                if (push.lengthSqr() > 1e-4) t.push(push.normalize().x * 0.12, 0.04, push.normalize().z * 0.12);
            }
        }
        for (SpellFx o : orbs) o.discard();
        ctx.sound("impact", c.position().add(0, 1.2, 0), 1.2f, 1f);
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        for (SpellFx o : orbs) o.discard();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return new ArrayList<>(ctx.around(ctx.caster().position(), ctx.f("radius") + ctx.f("orbit_r")));
    }
}
