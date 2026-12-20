package com.tylermessick.jjkcraft.move.flames;

import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import com.tylermessick.jjkcraft.move.TerrainChange;
import com.tylermessick.jjkcraft.core.ModAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * Flame Breath (executor "breath_cone", hold). The head pushes forward and a cone of fire pours from the mouth along the
 * look for as long as the key is held (df_breath follows the caster and turns with its look), spending {@code ce_per_s}
 * CE every second. Every {@code interval_t} ticks every body in the cone ({@code cone_deg} half-angle, {@code range}
 * blocks, stopped by walls) takes its share of {@code dps} and is set alight; where the cone ends on the ground a fire
 * catches every half second (TerrainChange, so it follows the technique block setting and claims).
 */
final class FlameBreath implements MoveExecutor {
    private SpellFx cone;

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        SorcererData d = caster.getData(ModAttachments.SORCERER);
        return d.ce < move.cost().cePerS() / 4f ? CastPipeline.Reject.LOW_CE : CastPipeline.Reject.NONE;
    }

    @Override
    public void start(Ctx ctx) {
        cone = ctx.fx(DfFx.BREATH).follow(ctx.caster()).len(ctx.f("range")).size(ctx.f("cone_deg")).life(0).spawn();
        cone.setDir(SpellKit.look(ctx));
    }

    @Override
    public boolean tick(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = SpellKit.look(ctx).normalize();
        if (cone != null && !cone.isRemoved()) cone.setDir(look);
        SorcererData d = ctx.data();
        if (d != null && ctx.player() != null) {
            float drain = ctx.move().cost().cePerS() / 20f;
            if (CastPipeline.FREE.test(ctx.player(), ctx.move())) drain = 0;
            if (d.ce < drain) {
                end(ctx);
                return false;
            }
            d.ce -= drain;
            if (ctx.activeTicks() % 10 == 0) CeSystem.sync(ctx.player(), false);
        }
        if (ctx.released() && ctx.activeTicks() >= 4) {
            end(ctx);
            return false;
        }
        int every = Math.max(1, ctx.params().i("interval_t", 5));
        if (ctx.activeTicks() % every == 0) burn(ctx, c, look, every);
        if (ctx.activeTicks() % 8 == 0) ctx.sound("travel", c.getEyePosition().add(look.scale(2)), 0.8f, 0.9f + ctx.random().nextFloat() * 0.2f);
        return true;
    }

    private void burn(Ctx ctx, LivingEntity c, Vec3 look, int every) {
        float range = ctx.f("range");
        Vec3 mouth = c.getEyePosition().add(0, -0.18 * c.getScale(), 0).add(look.scale(0.3));
        Vec3 tip = mouth.add(look.scale(range));
        BlockHitResult wall = SpellKit.clip(ctx.level(), mouth, tip, c);
        float reach = wall != null ? (float) wall.getLocation().distanceTo(mouth) + 0.6f : range;
        float dmg = ctx.f("dps") * every / 20f;
        for (LivingEntity t : Fx.cone(ctx.level(), mouth, look, ctx.f("cone_deg"), reach, c)) {
            if (SpellKit.clip(ctx.level(), mouth, t.position().add(0, t.getBbHeight() * 0.5, 0), c) != null) continue;
            if (ctx.hit(t, dmg) > 0 && ctx.activeTicks() % 10 == 0) ctx.sound("impact", t.position(), 0.5f, 1.1f);
            t.igniteForTicks(ctx.i("burn_t"));
        }
        if (wall != null && ctx.activeTicks() % 10 == 0) {
            BlockPos at = wall.getBlockPos().relative(wall.getDirection());
            BlockState fire = Blocks.FIRE.defaultBlockState();
            if (ctx.level().getBlockState(at).isAir() && fire.canSurvive(ctx.level(), at)) {
                TerrainChange.set(ctx.level(), Map.of(at, fire), TerrainChange.Mode.config(), c, 0f);
            }
        }
    }

    private void end(Ctx ctx) {
        if (cone != null) cone.discard();
        JjkAnimations.stop(ctx.caster(), "flame_breath");
        if (ctx.player() != null) CeSystem.sync(ctx.player(), true);
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        end(ctx);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
