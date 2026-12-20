package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Cleave (executor "shrine_touch_strike"): the open palm touches the target within {@code reach} on the contact frame and
 * the cut adjusts itself to what it touched: {@code damage + max_hp_share * max HP} (players hit by a player: the
 * {@code pvp_max_hp_share}, Build spec section 9), times a toughness factor from the target's armor and armor toughness
 * (capped), as a soul hit (armor does not reduce it; the toughness factor already answered it). The target is chopped
 * by a star of 3 to 6 cuts through its body (more for tougher targets) a tick apart, both freeze for {@code hitstop_t}.
 */
public final class Cleave implements MoveExecutor {
    private boolean done;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.pastContact()) return true;
        done = true;
        strike(ctx);
        return false;
    }

    @Nullable
    static LivingEntity pick(Ctx ctx, Vec3 look) {
        LivingEntity c = ctx.caster();
        float reach = ctx.f("reach");
        LivingEntity t = Fx.lookTarget(c, look, reach);
        if (t != null) return t;
        List<LivingEntity> cone = Fx.cone(ctx.level(), c.getEyePosition(), look, ctx.params().f("cone_deg", 50f), reach + 0.5, c);
        return cone.isEmpty() ? null : cone.get(0);
    }

    /** The section 9 formula: (damage + share * max HP) * toughness factor. */
    public static float damage(LivingEntity caster, LivingEntity target, float base, float share, float pvpShare,
                               float perArmor, float perTough, float cap) {
        boolean pvp = caster instanceof Player && target instanceof Player;
        float d = base + (pvp ? pvpShare : share) * target.getMaxHealth();
        return d * toughness(target, perArmor, perTough, cap);
    }

    public static float toughness(LivingEntity t, float perArmor, float perTough, float cap) {
        double armor = t.getAttributes().hasAttribute(Attributes.ARMOR) ? t.getAttributeValue(Attributes.ARMOR) : 0;
        double tough = t.getAttributes().hasAttribute(Attributes.ARMOR_TOUGHNESS) ? t.getAttributeValue(Attributes.ARMOR_TOUGHNESS) : 0;
        return (float) Mth.clamp(1 + armor * perArmor + tough * perTough, 1, cap);
    }

    private void strike(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = c.getLookAngle();
        LivingEntity t = pick(ctx, look);
        if (t == null) {
            ctx.sound("travel", c.getEyePosition().add(Fx.flat(look).scale(1.2)), 0.8f, 1.15f);
            return;
        }
        var p = ctx.params();
        float dmg = damage(c, t, ctx.f("damage"), p.f("max_hp_share", 0.2f), p.f("pvp_max_hp_share", 0.1f),
                p.f("toughness_per_armor", 0.025f), p.f("toughness_per_toughness", 0.04f), p.f("toughness_cap", 1.6f));
        double armor = t.getAttributes().hasAttribute(Attributes.ARMOR) ? t.getAttributeValue(Attributes.ARMOR) : 0;
        int cuts = Mth.clamp(p.i("cuts_min", 3) + (int) Math.round(armor / 7.0), p.i("cuts_min", 3), p.i("cuts_max", 6));
        Vec3 dir = t.getBoundingBox().getCenter().subtract(c.getEyePosition()).normalize();
        ctx.fx(Sr.CLEAVE).follow(t).dir(dir).size(Math.max(0.6f, t.getBbWidth())).len(t.getBbHeight()).style(cuts).life(40).spawn();
        float dealt = ctx.hit(t, dmg);
        ctx.sound("impact", t.getBoundingBox().getCenter(), 1.2f, 0.9f);
        if (dealt <= 0) return;
        int stop = p.i("hitstop_t", 4);
        long now = ctx.level().getGameTime();
        Freeze.hold(t, now + stop, Freeze.Kind.HITSTOP);
        Freeze.hold(c, now + stop, Freeze.Kind.HITSTOP);
        ctx.schedule(stop + 1, () -> {
            if (t.isAlive()) Fx.knock(t, Fx.flat(dir), 0.45);
        });
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
