package com.tylermessick.jjkcraft.move.idle;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.idle.IdleEntities;
import com.tylermessick.jjkcraft.entity.idle.SoulIsomer;
import com.tylermessick.jjkcraft.entity.idle.TransfiguredHuman;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Polymorphic Soul Isomer (executor "minion_launch"). The caster sweeps an arm toward the target and every stored
 * Transfigured Human, one every {@code stagger_t} ticks, folds in on itself and is flung as a fleshy missile
 * (SoulIsomer, its own GeckoLib model): it leaps off from where the minion stood, arcs over and homes on the body under
 * the crosshair (else the look point), {@code speed} blocks a tick, and bursts on the first body or block: {@code damage}
 * on the soul to what it hits and half to anything within 1.5 blocks (it_burst). Refused (NEEDS) with no minions.
 */
final class IsomerLaunch implements MoveExecutor {
    static final class Shot {
        TransfiguredHuman from;
        SoulIsomer e;
        Vec3 vel;
        int at, age;
        boolean done;
    }

    private final List<Shot> shots = new ArrayList<>();
    @Nullable private LivingEntity quarry;
    private Vec3 point;
    private boolean launched;

    static List<TransfiguredHuman> minions(LivingEntity c) {
        return Owned.entities(c.getUUID(), TransfiguredHuman.class).stream().filter(x -> x.isAlive() && x.active())
                .sorted(Comparator.comparingDouble(x -> x.distanceToSqr(c))).toList();
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        if (minions(caster).isEmpty()) {
            caster.displayClientMessage(Component.translatable("jjkcraft.isomer.none"), true);
            return CastPipeline.Reject.NEEDS;
        }
        return CastPipeline.Reject.NONE;
    }

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (!launched) {
            if (!ctx.pastContact()) return true;
            launched = true;
            LivingEntity c = ctx.caster();
            Vec3 look = SpellKit.look(ctx);
            quarry = SpellKit.pick(ctx, look, ctx.f("range"), 12);
            point = Fx.lookPoint(c, look, ctx.f("range"));
            int i = 0;
            for (TransfiguredHuman h : minions(c)) {
                Shot s = new Shot();
                s.from = h;
                s.at = ctx.activeTicks() + i++ * ctx.params().i("stagger_t", 4);
                shots.add(s);
            }
        }
        boolean any = false;
        for (Shot s : shots) {
            if (s.done) continue;
            any = true;
            if (s.e == null) {
                if (ctx.activeTicks() >= s.at) fold(ctx, s);
                continue;
            }
            fly(ctx, s);
        }
        return any;
    }

    private Vec3 goal() {
        return quarry != null && quarry.isAlive() ? quarry.position().add(0, quarry.getBbHeight() * 0.55, 0) : point;
    }

    private void fold(Ctx ctx, Shot s) {
        TransfiguredHuman h = s.from;
        if (h == null || !h.isAlive()) {
            s.done = true;
            return;
        }
        Vec3 at = h.position().add(0, 1.0, 0);
        h.pool(h.position(), 0.8f, 14, null);
        h.discard();
        SoulIsomer e = new SoulIsomer(IdleEntities.SOUL_ISOMER.get(), ctx.level());
        e.setPos(at.x, at.y, at.z);
        e.setOwnerId(ctx.caster().getId());
        Vec3 g = goal().subtract(at);
        s.vel = g.normalize().scale(ctx.f("speed") * 0.6).add(0, 0.35, 0);
        e.setDeltaMovement(s.vel);
        ctx.level().addFreshEntity(e);
        ctx.own(e);
        s.e = e;
        ctx.sound("travel", at, 1f, 0.9f + shots.indexOf(s) * 0.05f);
    }

    private void fly(Ctx ctx, Shot s) {
        s.age++;
        Vec3 pos = s.e.position();
        Vec3 want = goal().subtract(pos);
        s.vel = SpellKit.steer(s.vel, want, Math.min(0.5, ctx.params().f("turn", 0.2f) + s.age * 0.01), ctx.f("speed"));
        Vec3 next = pos.add(s.vel);
        List<LivingEntity> touch = SpellKit.swept(ctx.level(), pos, next, 0.6, ctx.caster());
        touch.removeIf(x -> x instanceof TransfiguredHuman th && ctx.caster().getUUID().equals(th.ownerUuid()));
        BlockHitResult wall = SpellKit.clip(ctx.level(), pos, next, s.e);
        if (!touch.isEmpty() || wall != null || s.age > 70) {
            Vec3 at = !touch.isEmpty() ? touch.get(0).position().add(0, touch.get(0).getBbHeight() * 0.5, 0)
                    : wall != null ? wall.getLocation() : next;
            burst(ctx, s, at, touch.isEmpty() ? null : touch.get(0));
            return;
        }
        s.e.setDeltaMovement(s.vel);
    }

    private void burst(Ctx ctx, Shot s, Vec3 at, @Nullable LivingEntity hit) {
        s.done = true;
        s.e.discard();
        float dmg = ctx.f("damage");
        if (hit != null) ctx.hit(hit, dmg, Hit.SOUL);
        for (LivingEntity t : ctx.around(at, 1.5)) {
            if (t == hit || (t instanceof TransfiguredHuman th && ctx.caster().getUUID().equals(th.ownerUuid()))) continue;
            ctx.hit(t, dmg * 0.5f, Hit.SOUL);
        }
        ctx.fx(ItFx.BURST).at(at).dir(s.vel).size(1.1f).life(18).style(shots.indexOf(s)).spawn();
        ctx.sound("impact", at, 1f, 0.9f + shots.indexOf(s) * 0.06f);
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        for (Shot s : shots) if (s.e != null) s.e.discard();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
