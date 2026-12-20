package com.tylermessick.jjkcraft.move.boogie;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Brother Rush (executor "swap_combo"): three swaps and three reinforced punches in 1.5 s.
 * <ol>
 *   <li>Tick 0: a pebble flicked to the ground {@code pebble_ahead} blocks in front. Clap 1: the target swaps with the
 *       pebble and lands in front of the caster; punch 1.</li>
 *   <li>Clap 2: the caster swaps with the target and is suddenly behind it, turned to face it; punch 2.</li>
 *   <li>Clap 3: swapped back again; punch 3 is a melee hit, so a reinforced caster can follow it with Black Flash.</li>
 * </ol>
 * Claps and punches land on {@code clap_ticks} / {@code punch_ticks} (the bw_brother_rush clip's frames).
 */
final class BrotherRush implements MoveExecutor {
    private LivingEntity target;
    private int[] claps = {2, 11, 20}, punches = {6, 15, 25};
    private int clap, punch;
    private Vec3 pebble;

    @Nullable
    private static LivingEntity pick(LivingEntity c, Vec3 look, Params p) {
        double range = p.f("range", 30f);
        Entity e = Boogie.pick(c, look, range, 0.5f);
        if (e instanceof LivingEntity le) return le;
        List<LivingEntity> cone = Fx.cone(c.level(), c.getEyePosition(), look, 14, range, c);
        return cone.isEmpty() ? null : cone.get(0);
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        target = pick(caster, caster.getLookAngle(), new Params(move));
        if (target != null) return CastPipeline.Reject.NONE;
        caster.displayClientMessage(Component.translatable("jjkcraft.boogie_woogie.no_target"), true);
        return CastPipeline.Reject.NEEDS;
    }

    private static int[] ints(JsonElement e, int[] def) {
        if (!(e instanceof JsonArray a) || a.isEmpty()) return def;
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsInt();
        return out;
    }

    @Override
    public void start(Ctx ctx) {
        claps = ints(ctx.params().raw("clap_ticks"), claps);
        punches = ints(ctx.params().raw("punch_ticks"), punches);
        if (target == null) target = pick(ctx.caster(), ctx.look(), ctx.params());
        LivingEntity c = ctx.caster();
        Vec3 flat = Fx.flat(ctx.look());
        pebble = Fx.surface(ctx.level(), c.position().add(flat.scale(ctx.f("pebble_ahead"))).add(0, 1, 0));
        Vec3 hand = c.getEyePosition().add(flat.scale(0.4)).add(0, -0.45, 0);
        ctx.fx(BwFx.PEBBLE).at(hand).target(pebble).life(claps[0] + 1).spawn();
    }

    @Override
    public boolean tick(Ctx ctx) {
        LivingEntity c = ctx.caster();
        if (target == null || !target.isAlive() || target.level() != c.level()) return false;
        int t = ctx.castTicks();
        if (clap < claps.length && t >= claps[clap]) {
            ctx.fx(BwFx.CLAP).follow(c).dir(ctx.look()).style(1).life(7).spawn(); // style 1: the palms meet at once
            if (clap == 0) {
                Vec3 from = target.position();
                ctx.fx(BwFx.SWAP).at(from).target(pebble).size(target.getBbHeight()).len(target.getBbWidth()).life(12).spawn();
                ctx.fx(BwFx.SWAP).at(pebble).target(from).size(0.4f).len(0.3f).style(1).life(12).spawn();
                Boogie.moveTo(target, pebble, target.getDeltaMovement().scale(0.2), target.getYRot(), target.getXRot());
                ctx.fx(BwFx.PEBBLE).at(from.add(0, 0.6, 0)).target(Fx.surface(ctx.level(), from.add(0, 0.5, 0))).life(10).spawn();
                ctx.sound("impact", from.add(0, 1, 0), 0.9f, 1.1f);
            } else {
                SwapExec.swapWithFx(ctx, c, target);
                face(c, target);
            }
            clap++;
        }
        if (punch < punches.length && t >= punches[punch]) {
            face(c, target);
            boolean last = punch == punches.length - 1;
            Vec3 flat = Fx.flat(target.position().subtract(c.position()));
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0).subtract(flat.scale(target.getBbWidth() * 0.5));
            float dmg = ctx.f("damage");
            float dealt = target.distanceTo(c) < 4.5f
                    ? (last && ctx.b("last_can_black_flash") ? ctx.hit(target, dmg, Hit.MELEE) : ctx.hit(target, dmg)) : 0f;
            ctx.fx(BwFx.PUNCH).at(at).dir(flat).size(last ? 1.3f : 0.9f).style(last ? 1 : 0).life(last ? 12 : 8).spawn();
            ctx.sound("travel", at, last ? 1.2f : 0.9f, last ? 0.85f : 1.0f + punch * 0.08f);
            if (dealt > 0) {
                Fx.knock(target, flat.add(0, last ? 0.3 : 0.05, 0), last ? 1.0 : 0.12);
                long now = ctx.level().getGameTime();
                Freeze.hold(target, now + (last ? 3 : 2), Freeze.Kind.HITSTOP);
            }
            punch++;
        }
        return punch < punches.length;
    }

    /** Turns the caster to face the target (players are told directly). */
    private static void face(LivingEntity c, LivingEntity t) {
        Vec3 d = t.position().subtract(c.position());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        if (c instanceof ServerPlayer sp) {
            if (Math.abs(net.minecraft.util.Mth.wrapDegrees(sp.getYRot() - yaw)) > 20)
                sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(), yaw, sp.getXRot());
        } else {
            c.setYRot(yaw);
            c.yHeadRot = yaw;
            c.yBodyRot = yaw;
        }
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return target == null ? List.of() : List.of(target);
    }
}
