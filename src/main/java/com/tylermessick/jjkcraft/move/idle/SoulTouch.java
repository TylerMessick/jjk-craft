package com.tylermessick.jjkcraft.move.idle;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Soul Touch (executor "touch_strike"). The palm draws back to the hip and drives forward open-handed (antic 5,
 * contact frame); the body under the crosshair within {@code reach} (else the nearest in a {@code cone_deg} cone) takes
 * {@code damage} on the soul (armor does nothing) and slowness II for {@code slow_t}. Both freeze for the hitstop; a cyan
 * handprint flashes on the body and the soul is jolted out of its back for a beat (it_palm).
 */
final class SoulTouch implements MoveExecutor {
    private boolean struck;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (struck) return false;
        if (!ctx.pastContact()) return true;
        struck = true;
        strike(ctx);
        return false;
    }

    private void strike(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = SpellKit.look(ctx);
        LivingEntity t = SpellKit.pick(ctx, look, ctx.f("reach"), ctx.params().f("cone_deg", 40f));
        Vec3 flat = Fx.flat(look);
        if (t == null) {
            ctx.sound("travel", SpellKit.hand(c, 1, 0.8f, 1.3f), 0.7f, 1.2f);
            return;
        }
        float dealt = ctx.hit(t, ctx.f("damage"), Hit.SOUL, Hit.MELEE);
        Fx.effect(t, MobEffects.MOVEMENT_SLOWDOWN, ctx.i("slow_t"), ctx.params().i("slow_amp", 1));
        Vec3 dir = t.position().subtract(c.position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() > 1e-4 ? dir.normalize() : flat;
        Vec3 contact = t.position().add(0, t.getBbHeight() * 0.62, 0).subtract(dir.scale(t.getBbWidth() * 0.5));
        ctx.fx(ItFx.PALM).follow(t).dir(dir).size(t.getBbHeight()).len(t.getBbWidth()).life(16).spawn();
        ctx.sound("impact", contact, 1f, 1f);
        if (dealt <= 0) return;
        int stop = ctx.params().i("hitstop_t", 3);
        long now = ctx.level().getGameTime();
        Freeze.hold(t, now + stop, Freeze.Kind.HITSTOP);
        Freeze.hold(c, now + stop, Freeze.Kind.HITSTOP);
        Vec3 push = dir;
        ctx.schedule(stop + 1, () -> { if (t.isAlive()) SpellKit.shove(t, t.getDeltaMovement().add(push.scale(0.45)).add(0, 0.12, 0)); });
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity t = SpellKit.pick(ctx, ctx.look(), ctx.f("reach"), 40);
        return t == null ? List.of() : List.of(t);
    }
}
