package com.tylermessick.jjkcraft.move.blood;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Flowing Red Scale (executor "buff"). Fists clench at the chest, the heart kicks, and the blood runs faster: for
 * {@code dur_t} the caster gets +{@code speed} movement and +{@code melee} melee damage (multiplied) and cannot be
 * given the effects in {@code immune} (any it has now are cleared). On the body: dark veins climb the arms, neck and
 * face, the skin flushes red, and a red vapor rises off the shoulders (bm_scale, follows). Ends on time, technique
 * change, death and logout.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
final class FlowingRedScale implements MoveExecutor {
    static final ResourceLocation SPEED = JjkCraft.id("flowing_red_scale_speed"), MELEE = JjkCraft.id("flowing_red_scale_melee");
    /** Who is under the buff, and which effects they are immune to. */
    static final Map<UUID, Set<Holder<MobEffect>>> ACTIVE = new HashMap<>();

    private boolean applied;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (applied) return false;
        if (!ctx.pastContact()) return true;
        applied = true;
        apply(ctx);
        return false;
    }

    private void apply(Ctx ctx) {
        LivingEntity c = ctx.caster();
        int dur = ctx.i("dur_t");
        SpellKit.modify(c, Attributes.MOVEMENT_SPEED, SPEED, ctx.f("speed"), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        SpellKit.modify(c, Attributes.ATTACK_DAMAGE, MELEE, ctx.f("melee"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        Set<Holder<MobEffect>> immune = new HashSet<>();
        for (String id : ctx.params().list("immune")) {
            ResourceLocation rl = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
            if (rl != null) BuiltInRegistries.MOB_EFFECT.getHolder(rl).ifPresent(h -> {
                immune.add(h);
                c.removeEffect(h);
            });
        }
        ACTIVE.put(c.getUUID(), immune);
        for (SpellFx old : com.tylermessick.jjkcraft.move.Owned.entities(c.getUUID(), SpellFx.class)) {
            if (BmFx.SCALE.equals(old.kind())) old.discard();
        }
        ctx.fx(BmFx.SCALE).follow(c).size(c.getBbHeight()).len(dur).life(dur).spawn();
        ctx.sound("travel", c.position().add(0, 1.2, 0), 1f, 1f);
        UUID id = c.getUUID();
        Runnable end = () -> end(c, id);
        ctx.schedule(dur, end);
        ctx.onCleanup(end);
    }

    static void end(LivingEntity c, UUID id) {
        if (ACTIVE.remove(id) == null) return;
        SpellKit.unmodify(c, Attributes.MOVEMENT_SPEED, SPEED);
        SpellKit.unmodify(c, Attributes.ATTACK_DAMAGE, MELEE);
        com.tylermessick.jjkcraft.move.Moves.play(c, "jjkcraft:flowing_red_scale.impact", 0.6f, 1f);
    }

    public static boolean active(Entity e) {
        return ACTIVE.containsKey(e.getUUID());
    }

    @SubscribeEvent
    static void onApplicable(MobEffectEvent.Applicable e) {
        Set<Holder<MobEffect>> im = ACTIVE.get(e.getEntity().getUUID());
        if (im != null && im.contains(e.getEffectInstance().getEffect())) e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
