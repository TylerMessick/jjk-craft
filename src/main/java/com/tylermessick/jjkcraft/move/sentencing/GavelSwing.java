package com.tylermessick.jjkcraft.move.sentencing;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.anim.JjkAnimations;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Gavel Strike (executor "melee_heavy") and Gavel Grow (executor "melee_sweep").
 * <p>Strike: the gavel goes up behind the head (antic 5) and comes straight down on the clip's contact frame (7):
 * {@code damage} as a heavy melee hit on the target under the crosshair within {@code reach} (else the nearest in a
 * {@code cone_deg} cone), hitstop 4 for both, a short shove; the brass seal of the impact stamps where it lands.
 * <p>Grow: the gavel swells to {@code grow} blocks long as it is drawn back (antic 7) and sweeps flat through a
 * {@code arc_deg} arc in front at contact (9): {@code damage} to everything inside {@code reach}, knocked out along the
 * swing; the giant head leaves a smear that hugs the arc and scuffs the ground.
 */
final class GavelSwing implements MoveExecutor {
    private boolean swung;

    boolean sweep(Ctx ctx) {
        return "melee_sweep".equals(ctx.move().executor());
    }

    @Override
    public void start(Ctx ctx) {
        JjkAnimations.Clip clip = ctx.clip();
        int life = (clip == null ? 16 : clip.lengthTicks()) + 4;
        ctx.fx(SentencingMoves.FX_PROP).follow(ctx.caster())
                .style(SentencingMoves.PROP_GAVEL | (sweep(ctx) ? SentencingMoves.PROP_GROW : 0))
                .size(sweep(ctx) ? ctx.params().f("grow", 5f) : 1f).life(life).spawn();
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (swung) return false;
        if (!ctx.pastContact()) return true;
        swung = true;
        if (sweep(ctx)) sweepHit(ctx);
        else strike(ctx);
        return false;
    }

    @Nullable
    static LivingEntity pick(Ctx ctx, Vec3 look) {
        LivingEntity c = ctx.caster();
        float reach = ctx.f("reach");
        LivingEntity t = Fx.lookTarget(c, look, reach);
        if (t != null) return t;
        List<LivingEntity> cone = Fx.cone(ctx.level(), c.getEyePosition(), look, ctx.params().f("cone_deg", 40f), reach + 0.5, c);
        return cone.isEmpty() ? null : cone.get(0);
    }

    private void strike(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = c.getLookAngle();
        Vec3 flat = Fx.flat(look);
        LivingEntity t = pick(ctx, look);
        if (t == null) {
            // the blow lands on the ground in front: the seal stamps the floor
            Vec3 at = Fx.surface(ctx.level(), c.position().add(flat.scale(1.8)).add(0, 1, 0));
            ctx.fx(SentencingMoves.FX_IMPACT).at(at).dir(new Vec3(0, 1, 0)).size(0.8f).style(1).life(14).spawn();
            ctx.sound("impact", at, 0.7f, 1.1f);
            return;
        }
        float dealt = ctx.hit(t, ctx.f("damage"), Hit.MELEE);
        Vec3 contact = t.position().add(0, t.getBbHeight() * 0.62, 0).subtract(flat.scale(t.getBbWidth() * 0.5));
        ctx.fx(SentencingMoves.FX_IMPACT).at(contact).dir(flat.scale(-1)).size(Math.max(1f, t.getBbHeight() / 1.8f)).life(14).spawn();
        ctx.sound("impact", contact, 1.1f, 0.95f);
        if (dealt <= 0) return;
        int stop = ctx.params().i("hitstop_t", 4);
        long now = ctx.level().getGameTime();
        Freeze.hold(t, now + stop, Freeze.Kind.HITSTOP);
        Freeze.hold(c, now + stop, Freeze.Kind.HITSTOP);
        double knock = ctx.params().f("knock", 0.55f);
        ctx.schedule(stop + 1, () -> {
            if (!t.isAlive()) return;
            double res = 1 - Math.max(0, Math.min(1, t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
            t.setDeltaMovement(t.getDeltaMovement().add(flat.x * knock * res, 0.18 * res, flat.z * knock * res));
            t.hurtMarked = true;
        });
    }

    /** Everything living inside {@code reach} and within half of {@code arc_deg} of the flat look. */
    static List<LivingEntity> arc(Ctx ctx, Vec3 flat) {
        LivingEntity c = ctx.caster();
        float reach = ctx.f("reach");
        double half = Math.toRadians(ctx.params().f("arc_deg", 150f) / 2);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : Fx.around(ctx.level(), c.position().add(0, 1, 0), reach + 1, c)) {
            Vec3 d = e.position().subtract(c.position());
            Vec3 df = new Vec3(d.x, 0, d.z);
            double dist = df.length() - e.getBbWidth() / 2;
            if (dist > reach || Math.abs(d.y) > 3.5) continue;
            if (df.lengthSqr() > 1e-4 && Math.acos(Math.max(-1, Math.min(1, df.normalize().dot(flat)))) > half) continue;
            out.add(e);
        }
        return out;
    }

    private void sweepHit(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 flat = Fx.flat(c.getLookAngle());
        float reach = ctx.f("reach");
        ctx.fx(SentencingMoves.FX_SWEEP).at(c.position()).dir(flat).size(reach).len(ctx.params().f("arc_deg", 150f)).life(16).spawn();
        ctx.sound("travel", c.position().add(flat.scale(2)), 1.1f, 0.85f);
        List<LivingEntity> hit = arc(ctx, flat);
        long now = ctx.level().getGameTime();
        int stop = ctx.params().i("hitstop_t", 3);
        boolean any = false;
        Vec3 right = new Vec3(-flat.z, 0, flat.x);
        for (LivingEntity t : hit) {
            float dealt = ctx.hit(t, ctx.f("damage"), Hit.MELEE);
            Vec3 contact = t.position().add(0, t.getBbHeight() * 0.5, 0);
            ctx.fx(SentencingMoves.FX_IMPACT).at(contact).dir(right).size(Math.max(1f, t.getBbHeight() / 1.6f)).style(2).life(12).spawn();
            if (dealt <= 0) continue;
            any = true;
            Freeze.hold(t, now + stop, Freeze.Kind.HITSTOP);
            Vec3 out = t.position().subtract(c.position());
            Vec3 dir = new Vec3(out.x, 0, out.z).normalize().scale(0.6).add(right.scale(0.55));
            double knock = ctx.params().f("knock", 1.0f);
            ctx.schedule(stop + 1, () -> {
                if (!t.isAlive()) return;
                double res = 1 - Math.max(0, Math.min(1, t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
                t.setDeltaMovement(t.getDeltaMovement().add(dir.x * knock * res, 0.3 * res, dir.z * knock * res));
                t.hurtMarked = true;
            });
        }
        if (any) {
            Freeze.hold(c, now + stop, Freeze.Kind.HITSTOP);
            ctx.sound("impact", c.position().add(flat.scale(reach * 0.6)), 1.2f, 0.85f);
        }
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        if (sweep(ctx)) return new ArrayList<>(arc(ctx, Fx.flat(ctx.look())));
        LivingEntity t = pick(ctx, ctx.look());
        return t == null ? List.of() : List.of(t);
    }
}
