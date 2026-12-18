package com.tylermessick.jjkcraft.move.idle;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Instant Spirit Body of Distorted Killing (executor "transform", cinematic). After the body folds inward and re-forms
 * (the cinematic's impact mark) the caster is the transformed body for {@code dur_t}: bigger (+{@code scale}), armored
 * (+{@code armor}), melee multiplied by 1 + {@code melee}, and every melee hit it lands is converted to soul damage
 * ({@link IdleEvents}). The shell (it_spirit) follows: bone plates over a stretched frame, a stitched face, cyan seams.
 * Ends on time, technique change, death and logout.
 */
final class SpiritBody implements MoveExecutor {
    static final ResourceLocation SCALE = JjkCraft.id("spirit_body_scale"), ARMOR = JjkCraft.id("spirit_body_armor"),
            MELEE = JjkCraft.id("spirit_body_melee");
    /** Transformed casters: when it ends, and the move (for the soul hits). */
    static final Map<UUID, MoveDef> ACTIVE = new HashMap<>();

    @Override
    public void start(Ctx ctx) {
        LivingEntity c = ctx.caster();
        int dur = ctx.i("dur_t");
        SpellKit.modify(c, Attributes.SCALE, SCALE, ctx.f("scale"), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        SpellKit.modify(c, Attributes.ARMOR, ARMOR, ctx.f("armor"), AttributeModifier.Operation.ADD_VALUE);
        SpellKit.modify(c, Attributes.ATTACK_DAMAGE, MELEE, ctx.f("melee"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        ACTIVE.put(c.getUUID(), ctx.move());
        for (SpellFx old : com.tylermessick.jjkcraft.move.Owned.entities(c.getUUID(), SpellFx.class)) if (ItFx.SPIRIT.equals(old.kind())) old.discard();
        ctx.fx(ItFx.SPIRIT).follow(c).size(c.getBbHeight()).len(dur).life(dur).spawn();
        ctx.sound("impact", c.position().add(0, 1.2, 0), 1.2f, 0.9f);
        UUID id = c.getUUID();
        Runnable end = () -> end(c, id);
        ctx.schedule(dur, end);
        ctx.onCleanup(end);
    }

    static void end(LivingEntity c, UUID id) {
        if (ACTIVE.remove(id) == null) return;
        SpellKit.unmodify(c, Attributes.SCALE, SCALE);
        SpellKit.unmodify(c, Attributes.ARMOR, ARMOR);
        SpellKit.unmodify(c, Attributes.ATTACK_DAMAGE, MELEE);
    }

    public static boolean active(Entity e) {
        return ACTIVE.containsKey(e.getUUID());
    }

    @Override
    public boolean tick(Ctx ctx) {
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
