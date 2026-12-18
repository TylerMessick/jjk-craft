package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.net.S2CCastRejected;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Shared Ten Shadows pieces: where a shikigami comes up, its shadow pool, spawning it, refusing a cast. */
final class Shadows {
    private Shadows() {}

    /** The caster's flat look and its right-hand side (for yaw 0, facing +Z, right is -X). */
    static Vec3 fwd(Ctx ctx) { return Fx.flat(ctx.look()); }
    static Vec3 right(Ctx ctx) { Vec3 f = fwd(ctx); return new Vec3(-f.z, 0, f.x); }

    /**
     * A ground spot {@code ahead} blocks along the flat look and {@code side} to the right, on the real surface, pulled
     * back toward the caster if a wall or a drop is in the way (so nothing rises inside a block).
     */
    static Vec3 spot(Ctx ctx, double ahead, double side, float width) {
        LivingEntity c = ctx.caster();
        Level level = c.level();
        Vec3 base = c.position();
        Vec3 off = fwd(ctx).scale(ahead).add(right(ctx).scale(side));
        for (int i = 0; i <= 4; i++) {
            double k = 1 - i * 0.25;
            Vec3 p = Fx.surface(level, base.add(off.scale(k)).add(0, 1.2, 0));
            if (Math.abs(p.y - base.y) <= 2.6 && free(level, p, width)) return p;
        }
        return Fx.surface(level, base.add(0, 0.5, 0));
    }

    private static boolean free(Level level, Vec3 p, float width) {
        BlockPos b = BlockPos.containing(p.x, p.y + 0.5, p.z);
        return level.getBlockState(b).getCollisionShape(level, b).isEmpty()
                && level.getBlockState(b.above()).getCollisionShape(level, b.above()).isEmpty();
    }

    /** Where the caster's own shadow lies (their feet on the ground). */
    static Vec3 feet(Ctx ctx) {
        return Fx.surface(ctx.level(), ctx.caster().position().add(0, 0.5, 0));
    }

    /**
     * A shadow pool: irregular liquid ink that flows out of the caster's shadow ({@code from}, or none) and spreads at
     * {@code at}. Radius {@code r}, lasting {@code life} ticks, lobes stretched along {@code dir}.
     */
    static SpellFx pool(Ctx ctx, Vec3 at, float r, int life, @Nullable Vec3 from, Vec3 dir) {
        return ctx.fx("ts_pool").at(at).size(r).life(life).style(ctx.seed() + (int) (at.x * 31 + at.z * 17)).target(from).dir(Fx.flat(dir)).spawn();
    }

    /** Ink clinging to a shikigami as it rises; follows the body for its rise plus the drip. */
    static void emerge(Ctx ctx, Shikigami s, int riseT) {
        ctx.fx("ts_emerge").follow(s).size(s.poolRadius()).len(riseT).life(riseT + 16).style(s.getId()).dir(Vec3.directionFromRotation(0, s.getYRot())).spawn();
    }

    /** Creates, places and adds a shikigami owned by the caster (rising out of the ground at {@code pos}). */
    static <T extends Shikigami> T spawn(Ctx ctx, EntityType<T> type, Vec3 pos, float yaw, int life, float hp) {
        return spawn(ctx, type, pos, yaw, life, hp, s -> {});
    }

    /** As above, with {@code pre} run before it is added (synced data set here reaches clients in the spawn packet). */
    static <T extends Shikigami> T spawn(Ctx ctx, EntityType<T> type, Vec3 pos, float yaw, int life, float hp, java.util.function.Consumer<T> pre) {
        ServerLevel level = ctx.level();
        T s = type.create(level);
        if (s == null) throw new IllegalStateException("could not create " + type);
        s.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        s.setYBodyRot(yaw);
        s.setYHeadRot(yaw);
        s.setup(ctx.caster(), ctx.move(), life, hp);
        pre.accept(s);
        level.addFreshEntity(s);
        ctx.own(s);
        int copies = twinning ? 1 : TenShadowsMoves.SUMMON_COPIES.applyAsInt(ctx.caster());
        if (copies > 1 && !(s instanceof com.tylermessick.jjkcraft.entity.tenshadows.ShadowRabbit)
                && !(s instanceof com.tylermessick.jjkcraft.entity.tenshadows.Nue n && n.carryCast())) {
            for (int i = 1; i < copies; i++) twin(ctx, type, pos, yaw, life, hp, pre, s, i);
        }
        return s;
    }

    private static boolean twinning;

    /**
     * A second of the same shikigami (Chimera Shadow Garden): its own pool opens beside the first, further out to the
     * same side (or to either side of a shikigami that rose straight ahead), and it rises out of it 3 ticks later with the
     * same setup.
     */
    private static <T extends Shikigami> void twin(Ctx ctx, EntityType<T> type, Vec3 pos, float yaw, int life, float hp,
                                                   java.util.function.Consumer<T> pre, T first, int n) {
        Level level = ctx.level();
        Vec3 off = pos.subtract(ctx.caster().position());
        double side = off.x * right(ctx).x + off.z * right(ctx).z;
        float r = first.poolRadius();
        Vec3 shift = Math.abs(side) > 0.6 ? right(ctx).scale(Math.signum(side) * (1.4 + r))
                : right(ctx).scale((n % 2 == 1 ? -1 : 1) * (1.2 + 1.2 * r));
        Vec3 at = Fx.surface(level, pos.add(shift).add(fwd(ctx).scale(-0.4)).add(0, 1.2, 0));
        if (Math.abs(at.y - pos.y) > 2.6 || !free(level, at, first.getBbWidth())) {
            at = Fx.surface(level, pos.add(fwd(ctx).scale(-(1.2 + r))).add(0, 1.2, 0));
            if (Math.abs(at.y - pos.y) > 2.6 || !free(level, at, first.getBbWidth())) at = pos;
        }
        Vec3 spot = at;
        pool(ctx, spot, r, 30, pos, spot.subtract(pos).lengthSqr() > 1e-4 ? spot.subtract(pos) : fwd(ctx));
        ctx.schedule(3, () -> {
            twinning = true;
            try {
                T t = spawn(ctx, type, spot, yaw, life, hp, pre);
                emerge(ctx, t, 14);
            } finally {
                twinning = false;
            }
        });
    }

    static float yaw(Vec3 dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
    }

    /** The caster's live shikigami of a class. */
    static <T extends Shikigami> List<T> live(Ctx ctx, Class<T> type) {
        return Fx.only(Owned.entities(ctx.caster().getUUID(), type), s -> s.isAlive() && !s.dispelling());
    }

    /**
     * Refuses the cast after the fact (the shikigami is destroyed, or the caster cannot do it now): CE back, no
     * cooldown, the fizzle on the slot, and a line on the action bar.
     */
    static void refuse(Ctx ctx, String langKey, Object... args) {
        ServerPlayer p = ctx.player();
        if (p == null) return;
        SorcererData d = ctx.data();
        if (d != null) {
            d.ce = Math.min(CeSystem.maxCe(d), d.ce + ctx.spent());
            d.cooldowns.remove(Moves.key(ctx.move()));
            CeSystem.sync(p, true);
        }
        PacketDistributor.sendToPlayer(p, new S2CCastRejected(ctx.move().slot(), ctx.move().id(), CastPipeline.Reject.LOCKED.ordinal()));
        p.displayClientMessage(Component.translatable(langKey, args).withStyle(ChatFormatting.DARK_PURPLE), true);
    }

    /** "returns in 3 min" style remaining time for an action-bar line. */
    static Component remaining(long until, long now) {
        if (until == ShadowData.FOREVER) return Component.translatable("jjkcraft.ten_shadows.never");
        long s = Math.max(1, (until - now) / 20);
        return s >= 60 ? Component.translatable("jjkcraft.ten_shadows.minutes", (s + 59) / 60)
                : Component.translatable("jjkcraft.ten_shadows.seconds", s);
    }
}
