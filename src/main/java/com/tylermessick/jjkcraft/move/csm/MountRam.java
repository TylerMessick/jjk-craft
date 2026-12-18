package com.tylermessick.jjkcraft.move.csm;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Prism Serpent (executor "mount_ram"): only with the Prism Serpent (a Grade 1 curse) in the roster. It surges out
 * under the caster, who rides it as it rams along the caster's look for {@code dur_t} ticks at {@code speed} b/t
 * (steered by the look), hitting every body in its {@code width} path once for {@code damage}, until it reaches
 * {@code range} or strikes terrain. Nearly unbreakable: it takes {@code damage_taken} of any damage. Then the rider
 * hops off and the serpent goes home to its slot.
 */
final class MountRam implements MoveExecutor {
    private TechBData.Entry entry;
    private CurseEntity serpent;
    private SpellFx bow;
    private final Set<Integer> hit = new HashSet<>();
    private double travelled;
    private boolean ended;

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        String want = new Params(move).s("requires", "prism_serpent");
        for (TechBData.Entry e : TechB.data(caster).roster) {
            if (want.equals(e.curse) && e.out == null) {
                entry = e;
                return CastPipeline.Reject.NONE;
            }
        }
        caster.displayClientMessage(Component.translatable("jjkcraft.csm.needs_serpent"), true);
        return CastPipeline.Reject.NEEDS;
    }

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        ServerPlayer p = ctx.player();
        if (p == null || entry == null || ended) return false;
        if (serpent == null) {
            if (!ctx.pastContact()) return true;
            Vec3 at = p.position().add(0, 0.2, 0);
            serpent = Csm.spawn(p, entry, at, ctx.i("dur_t") + 40, ctx.f("damage_taken"), true);
            if (serpent == null) return false;
            serpent.setNoAi(true);
            serpent.setNoGravity(true);
            p.startRiding(serpent, true);
            bow = ctx.fx(SmFx.RAM).follow(serpent).dir(ctx.look()).size(ctx.f("width")).life(0).spawn();
            ctx.fx(SmFx.RELEASE).at(Fx.surface(ctx.level(), at.add(0, 1, 0))).size(serpent.getBbHeight()).len(serpent.getBbWidth())
                    .style(entry.grade).life(20).spawn();
            ctx.sound("cast", at.add(0, 1, 0), 1.2f, 0.9f);
            return true;
        }
        if (!serpent.isAlive() || !p.isAlive()) return end(ctx, false);
        int t = ctx.activeTicks() - ctx.contactTick();
        Vec3 dir = p.getLookAngle();
        dir = new Vec3(dir.x, Math.max(-0.5, Math.min(0.5, dir.y)), dir.z).normalize();
        double speed = ctx.f("speed") * Math.min(1, 0.35 + t / 6.0); // surges up to full speed over 4 ticks
        Vec3 from = serpent.position().add(0, serpent.getBbHeight() * 0.5, 0);
        Vec3 step = dir.scale(speed);
        BlockHitResult wall = ctx.level().clip(new ClipContext(from, from.add(dir.scale(speed + serpent.getBbWidth() * 0.6)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, serpent));
        if (wall.getType() == HitResult.Type.BLOCK) {
            ctx.sound("impact", wall.getLocation(), 1.4f, 0.8f);
            ctx.fx("spark").at(wall.getLocation()).size(1.6f).life(12).spawn();
            return end(ctx, true);
        }
        Vec3 np = serpent.position().add(step);
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        serpent.moveTo(np.x, np.y, np.z, yaw, (float) -Math.toDegrees(Math.asin(dir.y)));
        serpent.yHeadRot = yaw;
        serpent.yBodyRot = yaw;
        serpent.setDeltaMovement(step);
        serpent.hurtMarked = true;
        if (bow != null) bow.setDir(dir);
        travelled += speed;
        float w = ctx.f("width");
        AABB box = serpent.getBoundingBox().inflate(w * 0.5).expandTowards(step);
        for (LivingEntity e : ctx.level().getEntitiesOfClass(LivingEntity.class, box, x -> x != p && x != serpent && x.isAlive() && !Csm.friends(p, x))) {
            if (!hit.add(e.getId())) continue;
            ctx.hit(e, ctx.f("damage"));
            Fx.knock(e, dir.add(0, 0.35, 0), ctx.f("knockback"));
            ctx.sound("impact", e.position().add(0, 1, 0), 1.1f, 1f);
        }
        if (t % 6 == 0) ctx.sound("travel", np, 0.8f, 1f);
        if (travelled >= ctx.f("range") || t >= ctx.i("dur_t")) return end(ctx, false);
        return true;
    }

    private boolean end(Ctx ctx, boolean crashed) {
        ended = true;
        ServerPlayer p = ctx.player();
        if (bow != null) bow.discard();
        if (serpent != null) {
            if (p != null && p.getVehicle() == serpent) {
                p.stopRiding();
                p.setDeltaMovement(p.getDeltaMovement().add(0, crashed ? 0.5 : 0.35, 0));
                p.hurtMarked = true;
                p.resetFallDistance();
            }
            if (p != null) Csm.recall(p, serpent);
            else serpent.discard();
        }
        return false;
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (!ended) end(ctx, false);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return new ArrayList<>();
    }
}
