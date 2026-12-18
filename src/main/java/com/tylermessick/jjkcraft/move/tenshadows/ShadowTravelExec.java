package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.warden.Warden;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * "shadow_travel" (toggle): the shadow_sink clip takes the caster down into their own shadow (12 t), then they move
 * under the floor: hidden, untargetable (except by a Warden's senses), unable to attack, and fast. Only a shadow pool
 * slides over the ground where they are. Light of max_light + 1 or more at the feet refuses the sink and throws them
 * back out. Sneaking while under opens the shadow inventory. Toggling off, running out of CE or any cleanup brings
 * them back up through the ink.
 */
public final class ShadowTravelExec implements MoveExecutor {
    private static final ResourceLocation SPEED = JjkCraft.id("shadow_travel_speed");
    private static final ResourceLocation STEP = JjkCraft.id("shadow_travel_step");
    /** Extra step height while under: a shadow flows up a full block (0.6 + 0.5) instead of stopping at each riser. */
    private static final double STEP_ADD = 0.5;
    /** The sink clip's length: after it the caster is under. */
    static final int SINK_T = 12;
    /** Player walking speed in blocks per tick at the base movement attribute (0.1). */
    private static final double WALK_BPT = 0.216;

    private int t;
    private boolean under, blocked, wasSneaking;
    @Nullable private SpellFx pool;

    @Override
    public void start(Ctx ctx) {
        ServerPlayer p = ctx.player();
        if (p == null) { blocked = true; return; }
        if (ShadowTravel.tooBright(ctx.level(), p.blockPosition(), ctx.i("max_light"))) {
            blocked = true;
            Shadows.refuse(ctx, "jjkcraft.ten_shadows.too_bright", ctx.i("max_light") + 1);
            return;
        }
        pool = ctx.fx("st_pool").follow(p).size(0.95f).life(0).style(ctx.seed()).spawn();
        ctx.onCleanup(() -> surface(ctx, p, false));
    }

    @Override
    public boolean tick(Ctx ctx) {
        ServerPlayer p = ctx.player();
        if (blocked || p == null) return false;
        t++;
        if (t == SINK_T) submerge(ctx, p);
        if (ShadowTravel.tooBright(ctx.level(), p.blockPosition(), ctx.i("max_light"))) {
            p.displayClientMessage(Component.translatable("jjkcraft.ten_shadows.forced_out").withStyle(ChatFormatting.DARK_PURPLE), true);
            surface(ctx, p, true);
            return false;
        }
        if (under) {
            boolean sneak = p.isShiftKeyDown();
            if (sneak && !wasSneaking && p.containerMenu == p.inventoryMenu) {
                ShadowTravel.openInventory(p, ctx.params().i("inventory_slots", 9));
                ctx.sound("impact", p.position(), 0.5f, 1.5f);
            }
            wasSneaking = sneak;
            if (t % 10 == 0) {
                for (Mob m : ctx.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p)) {
                    if (!(m instanceof Warden)) m.setTarget(null);
                }
            }
            if (t % 16 == 0 && p.getDeltaMovement().horizontalDistanceSqr() > 0.002) ctx.sound("travel", p.position(), 0.35f, 1.0f);
            p.resetFallDistance();
        }
        return true;
    }

    private void submerge(Ctx ctx, ServerPlayer p) {
        under = true;
        ShadowTravel.set(p, true);
        p.setInvisible(true);
        AttributeInstance s = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (s != null) {
            s.removeModifier(SPEED);
            double mult = ctx.f("speed") / WALK_BPT - 1;
            s.addTransientModifier(new AttributeModifier(SPEED, mult, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance step = p.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) {
            step.removeModifier(STEP);
            step.addTransientModifier(new AttributeModifier(STEP, STEP_ADD, AttributeModifier.Operation.ADD_VALUE));
        }
        for (Mob m : ctx.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p)) {
            if (!(m instanceof Warden)) m.setTarget(null);
        }
    }

    /** Back up through the ink. Safe to call more than once. */
    private void surface(Ctx ctx, ServerPlayer p, boolean fx) {
        boolean was = under || pool != null;
        under = false;
        ShadowTravel.set(p, false);
        if (!p.hasEffect(MobEffects.INVISIBILITY)) p.setInvisible(false);
        AttributeInstance s = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (s != null) s.removeModifier(SPEED);
        AttributeInstance step = p.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.removeModifier(STEP);
        if (pool != null) {
            pool.discard();
            pool = null;
        }
        if (fx && was && p.isAlive()) {
            ctx.fx("st_rise").follow(p).size(0.95f).life(16).style(ctx.seed()).spawn();
            ctx.sound("impact", p.position(), 0.8f, 1.0f);
        }
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        ServerPlayer p = ctx.player();
        if (p != null) surface(ctx, p, reason != StopReason.CLEANUP);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
