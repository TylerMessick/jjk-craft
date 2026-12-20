package com.tylermessick.jjkcraft.move.blood;

import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Piercing Blood (executor "beam", charge input). While the key is held the palms press together and a ball of blood
 * compresses between them (bm_ball, growing denser with the charge; the blood_palms hand sign). On release, or at
 * charge_t, the palms thrust forward and the blood leaves as a thin, very fast line with a dense core (bm_beam), a sonic
 * ring at the muzzle (bm_muzzle). The line stops at the first block and runs through up to {@code pierce} bodies along
 * it, each taking {@code damage} scaled by the charge (min_charge at a tap, full at charge_t) and a small push; every hit
 * sprays blood out of its back (bm_splash). A full charge plays the cinematic (cinematic_full_charge).
 */
final class PiercingBlood implements MoveExecutor {
    private SpellFx ball;
    private float charge;
    private boolean fired;

    @Override
    public void chargeTick(Ctx ctx) {
        float k = Mth.clamp(ctx.chargeTicks() / (float) Math.max(1, ctx.move().chargeT()), 0f, 1f);
        if (ball == null || ball.isRemoved()) {
            ball = ctx.fx(BmFx.BALL).follow(ctx.caster()).size(0f).life(0).spawn();
        }
        ball.setSize(k);
        ball.setLen(ctx.chargeTicks());
        if (ctx.chargeTicks() % 6 == 1) ctx.sound("cast", ctx.caster().position().add(0, 1.2, 0), 0.35f + 0.4f * k, 0.8f + 0.5f * k);
    }

    @Override
    public void start(Ctx ctx) {
        charge = Mth.clamp(ctx.chargeTicks() / (float) Math.max(1, ctx.move().chargeT()), 0f, 1f);
        if (ball == null || ball.isRemoved()) ball = ctx.fx(BmFx.BALL).follow(ctx.caster()).size(charge).life(0).spawn();
        ball.setSize(Math.max(charge, 0.25f));
        ball.setStyle(1); // thrust: the ball rides forward with the palms
        JjkAnimations.play(ctx.caster(), "piercing_blood_fire");
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (fired) return false;
        if (ctx.activeTicks() < ctx.params().i("fire_delay_t", 2)) return true;
        fired = true;
        fire(ctx);
        return false;
    }

    private void fire(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = SpellKit.look(ctx).normalize();
        float len = ctx.f("length"), radius = ctx.f("radius");
        Vec3 from = SpellKit.hand(c, 0, 0.55f, 1.28f).add(look.scale(0.2));
        // aim at what the crosshair sees, from the palms
        Vec3 aim = c.getEyePosition().add(look.scale(len));
        BlockHitResult wall = SpellKit.clip(ctx.level(), c.getEyePosition(), aim, c);
        if (wall != null) aim = wall.getLocation();
        Vec3 dir = aim.subtract(from);
        if (dir.lengthSqr() < 0.01) dir = look;
        dir = dir.normalize();
        Vec3 end = from.add(dir.scale(len));
        BlockHitResult block = SpellKit.clip(ctx.level(), from, end, c);
        if (block != null) end = block.getLocation();
        float dist = (float) end.distanceTo(from);
        int pierce = ctx.i("pierce");
        float dmg = ctx.f("damage") * Mth.lerp(charge, ctx.params().f("min_charge", 0.35f), 1f);
        List<LivingEntity> hit = new ArrayList<>(SpellKit.swept(ctx.level(), from, end, radius + 0.25, c));
        int n = 0;
        for (LivingEntity t : hit) {
            if (pierce >= 0 && n >= pierce) break;
            n++;
            ctx.hit(t, dmg, "projectile");
            SpellKit.shove(t, t.getDeltaMovement().add(dir.scale(ctx.params().f("knock", 0.5f))).add(0, 0.12, 0));
            Vec3 at = closest(from, dir, t.position().add(0, t.getBbHeight() * 0.55, 0));
            ctx.fx(BmFx.SPLASH).at(at.add(dir.scale(t.getBbWidth() * 0.4))).dir(dir).size(0.9f + 0.3f * charge).life(16).style(n).spawn();
            ctx.sound("impact", at, 0.9f, 1.0f + 0.1f * n);
        }
        ctx.fx(BmFx.BEAM).at(from).dir(dir).len(dist).size(radius * (0.55f + 0.45f * charge)).life(12).style(Math.round(charge * 10)).spawn();
        ctx.fx(BmFx.MUZZLE).at(from.add(dir.scale(0.35))).dir(dir).size(0.5f + 0.5f * charge).life(9).spawn();
        if (block != null) {
            Vec3 nrm = Vec3.atLowerCornerOf(block.getDirection().getNormal());
            ctx.fx(BmFx.SPLASH).at(end.add(nrm.scale(0.05))).dir(nrm.add(dir.scale(-0.3)).normalize()).size(0.8f).life(18).style(9).spawn();
        }
        ctx.sound("travel", from, 1.1f, 1.0f + 0.15f * (1 - charge));
        if (ball != null) ball.discard();
    }

    private static Vec3 closest(Vec3 a, Vec3 dir, Vec3 p) {
        double t = Math.max(0, p.subtract(a).dot(dir));
        return a.add(dir.scale(t));
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (ball != null) ball.discard();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = SpellKit.look(ctx).normalize();
        Vec3 end = c.getEyePosition().add(look.scale(ctx.f("length")));
        BlockHitResult b = SpellKit.clip(ctx.level(), c.getEyePosition(), end, c);
        if (b != null) end = b.getLocation();
        List<Entity> out = new ArrayList<>();
        for (LivingEntity t : SpellKit.swept(ctx.level(), c.getEyePosition(), end, ctx.f("radius") + 0.25, c)) {
            if (out.size() >= Math.max(1, ctx.i("pierce"))) break;
            out.add(t);
        }
        return out;
    }
}
