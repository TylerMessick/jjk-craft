package com.tylermessick.jjkcraft.move.idle;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.idle.IdleEntities;
import com.tylermessick.jjkcraft.entity.idle.TransfiguredHuman;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/**
 * Transfigured Humans (executor "minion_convert"). The caster grips the head of a villager, zombie or skeleton (the
 * types in {@code from}) under the crosshair within {@code range}, else the nearest one, and reshapes it: the body is
 * held while its flesh twists along stitched seams (it_transfig), then it is gone and a Transfigured Human stands in its
 * place, fighting for the caster. At most {@code max}: a fifth replaces the oldest. Refused (NEEDS) with nothing to
 * reshape in reach.
 */
final class Transfigure implements MoveExecutor {
    static final int TWIST_T = 12;
    @Nullable private LivingEntity victim;
    private int gripped = -1;

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        Params p = new Params(move);
        if (find(caster, caster.getLookAngle(), p) == null) {
            caster.displayClientMessage(Component.translatable("jjkcraft.transfigured_humans.none"), true);
            return CastPipeline.Reject.NEEDS;
        }
        return CastPipeline.Reject.NONE;
    }

    static boolean convertible(Entity e, Params p) {
        if (!(e instanceof Mob m) || !m.isAlive() || e instanceof TransfiguredHuman) return false;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
        return p.list("from").contains(id);
    }

    @Nullable
    static LivingEntity find(LivingEntity c, Vec3 look, Params p) {
        float range = p.f("range", 6f);
        LivingEntity t = Fx.lookTarget(c, look, range);
        if (t != null && convertible(t, p)) return t;
        List<LivingEntity> near = Fx.around(c.level(), c.position(), range, c);
        return near.stream().filter(e -> convertible(e, p)).min(Comparator.comparingDouble(e -> e.distanceToSqr(c))).orElse(null);
    }

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (gripped < 0) {
            if (!ctx.pastContact()) return true;
            victim = find(ctx.caster(), SpellKit.look(ctx), ctx.params());
            if (victim == null) return false;
            gripped = ctx.activeTicks();
            Freeze.hold(victim, ctx.level().getGameTime() + TWIST_T + 2, Freeze.Kind.HITSTOP);
            ctx.fx(ItFx.TRANSFIG).follow(victim).size(victim.getBbHeight()).len(TWIST_T).life(TWIST_T + 4).spawn();
            ctx.sound("travel", victim.position().add(0, 1, 0), 1f, 0.9f);
            return true;
        }
        if (ctx.activeTicks() - gripped < TWIST_T) return victim.isAlive();
        convert(ctx, victim);
        return false;
    }

    static TransfiguredHuman convert(Ctx ctx, LivingEntity victim) {
        LivingEntity c = ctx.caster();
        Vec3 at = victim.position();
        float yaw = victim.getYRot();
        int variant = victim instanceof Zombie ? TransfiguredHuman.FROM_ZOMBIE
                : victim instanceof AbstractSkeleton ? TransfiguredHuman.FROM_SKELETON : TransfiguredHuman.FROM_VILLAGER;
        Freeze.release(victim);
        victim.discard();
        TransfiguredHuman h = new TransfiguredHuman(IdleEntities.TRANSFIGURED_HUMAN.get(), ctx.level());
        h.moveTo(at.x, at.y, at.z, yaw, 0);
        h.yBodyRot = yaw;
        h.yHeadRot = yaw;
        h.setVariant(variant);
        h.setup(c, ctx.move(), -1, ctx.params().f("hp", 30f));
        h.setSlamDamage(ctx.params().f("damage", 5f));
        ctx.level().addFreshEntity(h);
        ctx.own(h);
        h.pool(at, 0.9f, 22, null);
        ctx.sound("impact", at.add(0, 1, 0), 1f, 0.95f);
        // at most max: the oldest folds away
        List<TransfiguredHuman> mine = Owned.entities(c.getUUID(), TransfiguredHuman.class).stream()
                .filter(x -> x.isAlive() && !x.dispelling()).sorted(Comparator.comparingInt(x -> -x.tickCount)).toList();
        int max = ctx.params().i("max", 4);
        for (int i = 0; i < mine.size() - max; i++) mine.get(i).dispel();
        return h;
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (victim != null) Freeze.release(victim);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }

    /** The entity types a cast may reshape (for the smoke scene and tests). */
    static boolean isFrom(EntityType<?> t, Params p) {
        return p.list("from").contains(BuiltInRegistries.ENTITY_TYPE.getKey(t).toString());
    }
}
