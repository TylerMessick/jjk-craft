package com.tylermessick.jjkcraft.move.idle;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Body Repel (executor "form_cycle"). Each tap reshapes the caster's own body to the next form in {@code forms}, then
 * back to its own shape: the blade arm (the right forearm stretches into a bone-edged blade: +{@code blade_reach} reach,
 * +{@code blade_damage} melee), wing glide (skin webs out between the arms and the flanks: a slow glide while falling,
 * {@code glide_fall} blocks a tick at most, drifting forward) and spike shell (bone spikes push out of the back and
 * shoulders: whoever strikes the caster in melee takes {@code thorns}). The flesh twists over the cast frame; the form
 * stays until the next tap, technique change, death or logout (it_form follows the caster).
 */
final class BodyRepel implements MoveExecutor {
    static final ResourceLocation REACH = JjkCraft.id("body_repel_reach"), BLADE = JjkCraft.id("body_repel_blade");
    public static final int NONE = 0, BLADE_ARM = 1, WING_GLIDE = 2, SPIKE_SHELL = 3;
    /** Current form per caster, and the params it was cast with. */
    static final Map<UUID, Integer> FORM = new HashMap<>();
    static final Map<UUID, float[]> STATS = new HashMap<>(); // thorns, glide fall

    private boolean done;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.pastContact()) return true;
        done = true;
        LivingEntity c = ctx.caster();
        int n = ctx.params().list("forms").size();
        int next = (form(c) + 1) % (n + 1);
        set(c, next, ctx);
        return false;
    }

    public static int form(Entity e) {
        return FORM.getOrDefault(e.getUUID(), NONE);
    }

    static void set(LivingEntity c, int form, Ctx ctx) {
        UUID id = c.getUUID();
        clear(c);
        for (SpellFx f : com.tylermessick.jjkcraft.move.Owned.entities(id, SpellFx.class)) if (ItFx.FORM.equals(f.kind())) f.discard();
        if (form != NONE) {
            FORM.put(id, form);
            STATS.put(id, new float[]{ctx.params().f("thorns", 4f), ctx.params().f("glide_fall", 0.06f)});
            if (form == BLADE_ARM) {
                SpellKit.modify(c, Attributes.ENTITY_INTERACTION_RANGE, REACH, ctx.params().f("blade_reach", 1.5f), AttributeModifier.Operation.ADD_VALUE);
                SpellKit.modify(c, Attributes.ATTACK_DAMAGE, BLADE, ctx.params().f("blade_damage", 6f), AttributeModifier.Operation.ADD_VALUE);
            }
            ctx.fx(ItFx.FORM).follow(c).style(form).size(c.getBbHeight()).life(0).spawn();
            ctx.onCleanup(() -> clear(c));
        }
        String key = form == NONE ? "none" : ctx.params().list("forms").get(form - 1);
        if (c instanceof Player p) p.displayClientMessage(Component.translatable("jjkcraft.body_repel.form." + key), true);
        ctx.sound(form == NONE ? "cast" : "impact", c.position().add(0, 1, 0), 0.9f, 0.9f + form * 0.08f);
    }

    static void clear(LivingEntity c) {
        FORM.remove(c.getUUID());
        STATS.remove(c.getUUID());
        SpellKit.unmodify(c, Attributes.ENTITY_INTERACTION_RANGE, REACH);
        SpellKit.unmodify(c, Attributes.ATTACK_DAMAGE, BLADE);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
