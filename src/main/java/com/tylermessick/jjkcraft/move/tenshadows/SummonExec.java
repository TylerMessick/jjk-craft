package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.entity.tenshadows.DivineDog;
import com.tylermessick.jjkcraft.entity.tenshadows.Nue;
import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import com.tylermessick.jjkcraft.entity.tenshadows.TsEntities;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * "summon" (Build spec section 7): Divine Dogs and Nue. The sign is made (sign_summon, release at tick 10); at tick 2
 * the caster's shadow runs out along the ground into a pool at each summon spot, and at tick 6 the shikigami starts to
 * rise out of it, so it is out of the ink just after the release frame.
 *
 * <p>Divine Dogs: white rises on the caster's left, black on the right. A dog that was destroyed stays away (one
 * in-game day); with one destroyed, holding Z merges the survivor into Divine Dog: Totality, which from then on is what
 * Z summons. Recasting while dogs are out sends them back into the shadow first.
 * <p>Nue: tap = it dives on the target (or the summoner's fight); hold = it carries the caster.
 */
public final class SummonExec implements MoveExecutor {
    /** Ticks into the cast when the pool appears and when the shikigami starts to rise. */
    static final int POOL_T = 2, RISE_T = 6;

    @Override
    public void start(Ctx ctx) {
        switch (ctx.move().id()) {
            case "divine_dogs" -> dogs(ctx);
            case "nue" -> nue(ctx);
            default -> com.tylermessick.jjkcraft.JjkCraft.LOG.warn("summon: no shikigami for move {}", ctx.move().id());
        }
    }

    @Override
    public boolean tick(Ctx ctx) {
        return false; // the shikigami lives on as owned entities; the caster is free after the sign
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity t = target(ctx, 24);
        return t == null ? List.of() : List.of(t);
    }

    @Nullable
    static LivingEntity target(Ctx ctx, double range) {
        Entity t = ctx.target();
        if (t instanceof LivingEntity le && !(t instanceof Shikigami s && s.isAlliedTo(ctx.caster()))) return le;
        LivingEntity look = Fx.lookTarget(ctx.caster(), ctx.look(), range);
        if (look instanceof Shikigami s && s.isAlliedTo(ctx.caster())) return null;
        return look;
    }

    // ---------------------------------------------------------------- Divine Dogs

    private static void dogs(Ctx ctx) {
        Player p = ctx.caster() instanceof Player pl ? pl : null;
        ShadowData sd = p != null ? TenShadowsMoves.data(p) : new ShadowData();
        long now = ctx.level().getGameTime();
        LivingEntity target = target(ctx, ctx.f("range"));
        int life = ctx.i("dur_t");
        float hp = ctx.f("hp"), bite = ctx.f("bite_damage");

        if (sd.totality) {
            if (sd.destroyed("divine_dog_totality", now)) {
                Shadows.refuse(ctx, "jjkcraft.ten_shadows.gone", Component.translatable("entity.jjkcraft.divine_dog_totality"),
                        Shadows.remaining(sd.until("divine_dog_totality"), now));
                return;
            }
            sendBack(ctx);
            totality(ctx, target, life);
            return;
        }
        boolean wDead = sd.destroyed("divine_dog_white", now), bDead = sd.destroyed("divine_dog_black", now);
        if (ctx.hold() && (wDead ^ bDead)) {
            // the surviving dog sinks and rises again as Totality
            sendBack(ctx);
            sd.totality = true;
            totality(ctx, target, life);
            if (p != null) p.displayClientMessage(Component.translatable("jjkcraft.ten_shadows.totality")
                    .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE), true);
            return;
        }
        if (wDead && bDead) {
            Shadows.refuse(ctx, "jjkcraft.ten_shadows.gone", Component.translatable("entity.jjkcraft.divine_dog"),
                    Shadows.remaining(Math.min(sd.until("divine_dog_white"), sd.until("divine_dog_black")), now));
            return;
        }
        sendBack(ctx);
        Vec3 from = Shadows.feet(ctx);
        List<Integer> variants = new ArrayList<>();
        if (!wDead) variants.add(DivineDog.WHITE);
        if (!bDead) variants.add(DivineDog.BLACK);
        for (int v : variants) {
            double side = v == DivineDog.WHITE ? -1.35 : 1.35;
            Vec3 at = Shadows.spot(ctx, 1.5, side, 1.1f);
            ctx.schedule(POOL_T, () -> Shadows.pool(ctx, at, 1.45f, 34, from, ctx.look()));
            ctx.schedule(RISE_T, () -> {
                DivineDog d = Shadows.spawn(ctx, TsEntities.DIVINE_DOG.get(), at, Shadows.yaw(Shadows.fwd(ctx)), life, hp, x -> {
                    x.setVariant(v);
                    x.setBiteDamage(bite);
                    x.setCastTarget(target);
                });
                Shadows.emerge(ctx, d, 14);
            });
        }
        ctx.sound("travel", ctx.caster().position(), 0.6f, 1.0f);
    }

    private static void totality(Ctx ctx, @Nullable LivingEntity target, int life) {
        Vec3 from = Shadows.feet(ctx);
        Vec3 at = Shadows.spot(ctx, 2.4, 0, 1.8f);
        ctx.schedule(POOL_T, () -> Shadows.pool(ctx, at, 2.4f, 42, from, ctx.look()));
        ctx.schedule(RISE_T + 2, () -> {
            DivineDog d = Shadows.spawn(ctx, TsEntities.DIVINE_DOG_TOTALITY.get(), at, Shadows.yaw(Shadows.fwd(ctx)), life,
                    ctx.params().f("totality_hp", 80), x -> {
                        x.setVariant(DivineDog.TOTALITY);
                        x.setBiteDamage(ctx.params().f("totality_bite", 9));
                        x.setCastTarget(target);
                    });
            Shadows.emerge(ctx, d, 17);
        });
        ctx.sound("travel", ctx.caster().position(), 0.9f, 0.7f);
    }

    /** Dogs already out sink back before the new ones rise. */
    private static void sendBack(Ctx ctx) {
        for (DivineDog d : Shadows.live(ctx, DivineDog.class)) d.dispel();
    }

    // ---------------------------------------------------------------- Nue

    private static void nue(Ctx ctx) {
        Player p = ctx.caster() instanceof Player pl ? pl : null;
        long now = ctx.level().getGameTime();
        if (p != null) {
            ShadowData sd = TenShadowsMoves.data(p);
            if (sd.destroyed("nue", now)) {
                Shadows.refuse(ctx, "jjkcraft.ten_shadows.gone", Component.translatable("entity.jjkcraft.nue"), Shadows.remaining(sd.until("nue"), now));
                return;
            }
        }
        boolean carry = ctx.hold();
        if (carry && ctx.caster().isPassenger()) {
            Shadows.refuse(ctx, "jjkcraft.ten_shadows.riding");
            return;
        }
        for (Nue n : Shadows.live(ctx, Nue.class)) {
            if (n.carrying()) n.ejectPassengers();
            n.dispel();
        }
        LivingEntity target = carry ? null : target(ctx, ctx.f("range"));
        Vec3 from = Shadows.feet(ctx);
        // hold: it rises beside the caster (right and a little behind), not behind them, so a third-person camera keeps the
        // caster in view while it climbs over
        Vec3 at = carry ? Shadows.spot(ctx, -0.5, 1.8, 1.6f) : Shadows.spot(ctx, 0.6, 1.7, 1.6f);
        int carryT = ctx.i("carry_t");
        int life = carry ? carryT + 120 : ctx.params().i("dur_t", 1200);
        ctx.schedule(POOL_T, () -> Shadows.pool(ctx, at, 1.9f, 32, from, at.subtract(from)));
        ctx.schedule(RISE_T, () -> {
            Nue n = Shadows.spawn(ctx, TsEntities.NUE.get(), at, Shadows.yaw(Shadows.fwd(ctx)), life, ctx.params().f("hp", 40), x -> {
                x.configure(carry, ctx.f("dive_damage"), ctx.i("stun_t"), carryT, ctx.params().i("redive_t", 100),
                        ctx.params().f("carry_speed", 0.72f));
                x.setCastTarget(target);
            });
            Shadows.emerge(ctx, n, 13);
        });
    }
}
