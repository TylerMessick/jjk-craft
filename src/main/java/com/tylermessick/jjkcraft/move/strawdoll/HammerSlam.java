package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Hammer Slam (executor "melee_launch"): heavy reinforced melee. The hammer winds back low (antic 5), comes up through
 * the target on the clip's contact frame (contact 2) for {@code damage} as a melee hit (it can open a Black Flash
 * window when reinforcing), both freeze for {@code hitstop_t}, then the target is launched about {@code launch} blocks
 * straight up with a small push along the swing. The target is the one under the crosshair within {@code reach}, else
 * the nearest in a {@code cone_deg} cone.
 */
final class HammerSlam implements MoveExecutor {
    private boolean swung;

    @Override
    public void start(Ctx ctx) {
        Props.spawn(ctx, SdFx.PROP_HAMMER | SdFx.MOVE_SLAM, 3);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (swung) return false;
        if (!ctx.pastContact()) return true;
        swung = true;
        swing(ctx);
        return false;
    }

    @Nullable
    private static LivingEntity pick(Ctx ctx, Vec3 look) {
        LivingEntity c = ctx.caster();
        float reach = ctx.f("reach");
        LivingEntity t = Fx.lookTarget(c, look, reach);
        if (t != null) return t;
        List<LivingEntity> cone = Fx.cone(ctx.level(), c.getEyePosition(), look, ctx.params().f("cone_deg", 45f), reach + 0.5, c);
        return cone.isEmpty() ? null : cone.get(0);
    }

    private void swing(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = c.getLookAngle();
        LivingEntity t = pick(ctx, look);
        Vec3 flat = Fx.flat(look);
        if (t == null) {
            ctx.sound("travel", c.getEyePosition().add(flat), 0.8f, 1.1f);
            return;
        }
        float dealt = ctx.hit(t, ctx.f("damage"));
        Vec3 contact = t.position().add(0, t.getBbHeight() * 0.45, 0).subtract(flat.scale(t.getBbWidth() * 0.5));
        Vec3 up = new Vec3(0, 1, 0).add(flat.scale(ctx.params().f("fan_lean", 0.35f))).normalize();
        ctx.fx(SdFx.SLAM).at(contact).dir(up).size(Math.max(1f, t.getBbHeight() / 1.8f)).life(12).spawn();
        ctx.sound("impact", contact, 1.1f, 0.9f);
        if (dealt <= 0) return;
        int stop = ctx.params().i("hitstop_t", 4);
        long now = ctx.level().getGameTime();
        Freeze.hold(t, now + stop, Freeze.Kind.HITSTOP);
        Freeze.hold(c, now + stop, Freeze.Kind.HITSTOP);
        float launch = ctx.f("launch");
        double push = ctx.params().f("push", 0.35f);
        ctx.schedule(stop + 1, () -> {
            if (!t.isAlive()) return;
            double res = 1 - Math.max(0, Math.min(1, t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
            if (res <= 0) return;
            Vec3 v = new Vec3(flat.x * push, launchSpeed(launch), flat.z * push).scale(res);
            t.setDeltaMovement(v);
            t.hurtMarked = true;
            t.hasImpulse = true;
            ctx.fx(SdFx.TRAIL).follow(t).target(t.position()).size(t.getBbWidth()).len(t.getBbHeight()).life(16).spawn();
        });
    }

    /** Upward speed that carries a living entity about {@code height} blocks up under vanilla gravity and drag. */
    static double launchSpeed(double height) {
        for (double v = 0.2; v < 4; v += 0.01) {
            double y = 0, vy = v;
            while (vy > 0) {
                y += vy;
                vy = (vy - 0.08) * 0.98;
            }
            if (y >= height) return v;
        }
        return 4;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity t = pick(ctx, ctx.look());
        return t == null ? List.of() : List.of(t);
    }
}
