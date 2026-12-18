package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Fuga, "Open" (executor "flame_arrow"): fire kindles in the palm, stretches into a bow and an arrow drawn back to the
 * cheek ({@link Sr#FUGA_DRAW}, drawn on the caster for everyone), the arrow is loosed on {@code release_t} and strikes the
 * target under the crosshair (else the look point, out to {@code range}) on {@code impact_t}: a dome explosion of
 * {@code blast_radius} for {@code damage} (falling to {@code edge_share} at the rim), a scorched crater, and a fire field
 * of {@code field_radius} that burns for {@code fire_field} seconds ({@code pvp_fire_field} against players).
 *
 * <p>The cinematic's impact mark is {@code impact_t} (1.8 s) in both FULL and SHORT (SHORT starts at 0, as Hollow
 * Purple's does, so the bow and the arrow in world time match the camera), so with a cinematic the executor starts on the
 * explosion; without one it waits for {@code impact_t} itself.
 */
public final class Fuga implements MoveExecutor {
    private Vec3 target;
    private SpellFx draw;
    private boolean blasted;

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        aim(ctx);
        List<Entity> out = new ArrayList<>(ctx.around(target, ctx.f("blast_radius")));
        return out;
    }

    private void aim(Ctx ctx) {
        if (target != null) return;
        LivingEntity c = ctx.caster();
        Vec3 look = ctx.look();
        float range = ctx.f("range");
        LivingEntity t = Fx.lookTarget(c, look, range);
        target = t != null ? t.position().add(0, t.getBbHeight() * 0.4, 0) : Fx.lookPoint(c, look, range);
        int impact = ctx.params().i("impact_t", 36), release = ctx.params().i("release_t", 28);
        draw = ctx.fx(Sr.FUGA_DRAW).follow(c).dir(look).target(target).size(impact).len(release).life(impact + 3).spawn();
    }

    @Override
    public void start(Ctx ctx) {
        aim(ctx);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (blasted) return false;
        int impact = ctx.params().i("impact_t", 36), release = ctx.params().i("release_t", 28);
        if (ctx.castTicks() == release && !ctx.inCinematic()) ctx.sound("travel", ctx.caster().getEyePosition(), 1.4f, 1f);
        if (!ctx.inCinematic() && ctx.castTicks() < impact) return true;
        blasted = true;
        blast(ctx, target);
        return false;
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (draw != null) draw.discard();
    }

    /** The explosion at {@code at}: damage, crater, the blast fx and the fire field. */
    static void blast(Ctx ctx, Vec3 at) {
        ServerLevel level = ctx.level();
        var p = ctx.params();
        float r = p.f("blast_radius", 8f), dmg = p.f("damage", 30f), edge = p.f("edge_share", 0.5f);
        Vec3 ground = Fx.surface(level, at.add(0, 0.6, 0));
        Vec3 c = Math.abs(ground.y - at.y) < 2.5 ? ground : at;
        for (LivingEntity e : ctx.around(c, r)) {
            double d = e.getBoundingBox().getCenter().distanceTo(c);
            float k = (float) Math.min(1, d / r);
            ctx.hit(e, dmg * (1 - (1 - edge) * k), "fire");
            e.setRemainingFireTicks(Math.max(e.getRemainingFireTicks(), 100));
            Vec3 away = e.position().subtract(c);
            away = away.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : away.normalize();
            Fx.knock(e, new Vec3(away.x, 0.35, away.z).normalize(), p.f("knockback", 1.4f) * (1 - 0.6 * k));
        }
        // crater: a bowl under the blast, soft and medium blocks only
        float cr = p.f("crater_radius", 3.2f), hard = p.f("crater_hardness", 3f);
        List<BlockPos> bowl = new ArrayList<>();
        BlockPos cb = BlockPos.containing(c);
        int ri = (int) Math.ceil(cr);
        for (int x = -ri; x <= ri; x++) for (int y = -ri; y <= 1; y++) for (int z = -ri; z <= ri; z++) {
            double dd = Math.sqrt(x * x + (y + 0.5) * (y + 0.5) * 2.2 + z * z);
            if (dd <= cr) bowl.add(cb.offset(x, y, z));
        }
        Cuts.sever(level, bowl, ctx.caster(), hard);
        ctx.fx(Sr.FUGA_BLAST).at(c).dir(ctx.look()).size(r).life(56).spawn();
        int fieldT = Math.round(p.f("fire_field", 20f) * 20), pvpT = Math.round(p.f("pvp_fire_field", 10f) * 20);
        float fr = p.f("field_radius", 10f), dps = p.f("field_dps", 2f);
        ctx.fx(Sr.FIRE_FIELD).at(c).size(fr).life(fieldT).spawn();
        ctx.sound("impact", c, 4f, 0.8f);
        LivingEntity caster = ctx.caster();
        boolean playerCaster = caster instanceof Player;
        int every = 10;
        Scheduler.repeat(caster.getUUID(), every, fieldT / every, i -> {
            for (LivingEntity e : Fx.around(level, c, fr, caster)) {
                if (e.getY() > c.y + 3) continue;
                if (playerCaster && e instanceof Player && i * every >= pvpT) continue;
                e.setRemainingFireTicks(Math.max(e.getRemainingFireTicks(), 30));
                com.tylermessick.jjkcraft.move.Hit.strike(caster, ctx.move(), e, dps * every / 20f, List.of("fire"));
            }
        });
    }

    /**
     * Malevolent Shrine's closing Fuga (15+ fingers): the whole draw and shot without a cinematic, from the owner at
     * {@code at}. Runs its own Ctx so it is owned by (and cleaned up with) the owner.
     */
    public static void auto(LivingEntity owner, MoveDef fuga, Vec3 at) {
        Vec3 look = at.subtract(owner.getEyePosition()).normalize();
        Ctx ctx = new Ctx(owner, fuga, look, -1, false, (int) owner.level().getGameTime());
        Fuga f = new Fuga();
        f.target = at;
        int impact = ctx.params().i("impact_t", 36), release = ctx.params().i("release_t", 28);
        f.draw = ctx.fx(Sr.FUGA_DRAW).follow(owner).dir(look).target(at).size(impact).len(release).life(impact + 3).spawn();
        if (owner instanceof ServerPlayer sp) {
            JjkAnimations.Clip clip = ctx.clip();
            if (clip != null) JjkAnimations.play(sp, clip.name());
        }
        ctx.sound("cast", owner.getEyePosition());
        Scheduler.schedule(owner.getUUID(), release, () -> ctx.sound("travel", owner.getEyePosition(), 1.4f, 1f));
        Scheduler.schedule(owner.getUUID(), impact, () -> {
            if (owner.isAlive()) blast(ctx, at);
        });
    }

    @Nullable
    Vec3 target() {
        return target;
    }
}
