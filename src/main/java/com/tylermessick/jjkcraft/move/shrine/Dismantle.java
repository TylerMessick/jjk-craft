package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dismantle (executor "invisible_slash"): on the clip's contact frame an unseen cut leaves the caster's fingers along the
 * look, {@code arc} blocks wide, out to {@code range} or the first hard block. It shows only as a 1-frame line, then as
 * clean grooves carved into the terrain it met and wound lines across every body it passed through ({@code damage}
 * each, piercing). Soft blocks in its plane are severed. Successive casts alternate the cut's angle (falling right,
 * falling left, near level), so a flurry of Dismantles crosses into X marks instead of stacking on one line.
 */
public final class Dismantle implements MoveExecutor {
    static final float[] ROLLS = {-34f, 32f, 8f};
    private static final Map<UUID, Integer> COUNT = new HashMap<>();
    private boolean done;

    static float nextRoll(Entity caster) {
        int n = COUNT.merge(caster.getUUID(), 1, Integer::sum);
        return ROLLS[(n - 1) % ROLLS.length];
    }

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.pastContact()) return true;
        done = true;
        LivingEntity c = ctx.caster();
        Vec3 look = c.getLookAngle();
        slash(ctx, c.getEyePosition().add(0, -0.18, 0), look, nextRoll(c), ctx.f("damage"), ctx.f("range"), ctx.f("arc") / 2f);
        return false;
    }

    /** One Dismantle cut from {@code from} along {@code dir}; also used by Takeover's AI and the domain's finale. */
    static void slash(Ctx ctx, Vec3 from, Vec3 dir, float roll, float damage, float range, float halfW) {
        ServerLevel level = ctx.level();
        float soft = ctx.params().f("soft_hardness", 0.6f);
        double reach = reach(level, from, dir, range, soft);
        Sr.Cut cut = Sr.Cut.of(from, dir, roll, halfW, 0.5, reach);
        int mark = ctx.params().i("mark_t", 90);
        Cuts.cutFx(ctx, cut, roll, Sr.F_DISMANTLE, mark);
        ctx.sound("travel", from.add(dir.scale(Math.min(6, reach * 0.5))), 0.9f, 1.0f + ctx.random().nextFloat() * 0.15f);
        if (ctx.params().b("cut_soft_blocks", true)) Cuts.severSoft(ctx, cut, soft, 24);
        List<LivingEntity> hit = Cuts.meets(level, cut, ctx.params().f("thickness", 0.45f), ctx.caster());
        for (LivingEntity e : hit) {
            ctx.hit(e, damage);
            Cuts.bodyCut(ctx, e, cut.f(), roll, Sr.F_DISMANTLE, 50);
            ctx.sound("impact", cut.crossing(e), 1f, 0.95f + ctx.random().nextFloat() * 0.2f);
        }
        if (hit.isEmpty() && reach < range - 0.1) ctx.sound("impact", cut.at(0, reach), 0.8f, 1.2f);
    }

    /** Distance along {@code dir} to the first block that is solid and not soft, or {@code range}. */
    static double reach(ServerLevel level, Vec3 from, Vec3 dir, double range, float soft) {
        Vec3 d = dir.normalize();
        for (double t = 0.5; t <= range; t += 0.2) {
            BlockPos p = BlockPos.containing(from.add(d.scale(t)));
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.getCollisionShape(level, p).isEmpty()) continue;
            if (Cuts.soft(level, p, s, soft)) continue;
            return Math.max(0.6, t);
        }
        return range;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
