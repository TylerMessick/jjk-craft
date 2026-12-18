package com.tylermessick.jjkcraft.combat;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.Optional;

/**
 * CE Reinforcement (move ce_reinforcement): hold Left Alt. Melee x1.30, armor +4, knockback resistance +0.5,
 * drains 4 CE/s; required for Black Flash. Numbers come from the move's data file.
 */
public final class Reinforcement {
    private Reinforcement() {}

    public static final ResourceLocation MOVE = JjkCraft.id("ce_reinforcement");
    private static final ResourceLocation MELEE = JjkCraft.id("reinforce_melee");
    private static final ResourceLocation ARMOR = JjkCraft.id("reinforce_armor");
    private static final ResourceLocation KBRES = JjkCraft.id("reinforce_kbres");

    public static Optional<MoveDef> def(ServerPlayer p) {
        return p.registryAccess().registry(JjkRegistries.MOVE).flatMap(r -> r.getOptional(MOVE));
    }

    private static float param(MoveDef m, String key, float fallback) {
        JsonElement e = m.params().get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsFloat() : fallback;
    }

    public static boolean canReinforce(ServerPlayer p, SorcererData d) {
        if (!d.origin.hasCe() || d.ce <= 0) return false;
        Optional<MoveDef> m = def(p);
        return m.isPresent() && d.gradeIndex >= m.get().unlock().grade();
    }

    public static void set(ServerPlayer p, boolean on) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (on && !canReinforce(p, d)) on = false;
        if (d.reinforcing == on) return;
        d.reinforcing = on;
        final boolean nowOn = on;
        def(p).ifPresent(m -> apply(p, nowOn ? m : null));
        if (on) {
            Sounds.play(p, Sounds.REINFORCE_ON, SoundSource.PLAYERS, 0.9f, 1f);
            com.tylermessick.jjkcraft.core.Tracked.mark(p);
        } else {
            com.tylermessick.jjkcraft.core.Tracked.mark(p);
        }
    }

    /** Per-tick drain; switches off when the pool runs dry. */
    public static void tick(ServerPlayer p, SorcererData d) {
        if (!d.reinforcing) return;
        Optional<MoveDef> m = def(p);
        float drain = m.map(x -> x.cost().cePerS()).orElse(0f) / 20f;
        if (m.isEmpty() || !d.origin.hasCe() || d.ce < drain) {
            set(p, false);
            return;
        }
        d.ce -= drain;
        if (p.level().getGameTime() % 40 == 0) Sounds.play(p, Sounds.REINFORCE_LOOP, SoundSource.PLAYERS, 0.35f, 1f);
    }

    private static void apply(ServerPlayer p, MoveDef m) {
        mod(p, Attributes.ATTACK_DAMAGE, MELEE, m == null ? 0 : param(m, "melee", 0), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        mod(p, Attributes.ARMOR, ARMOR, m == null ? 0 : param(m, "armor", 0), AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.KNOCKBACK_RESISTANCE, KBRES, m == null ? 0 : param(m, "kbres", 0), AttributeModifier.Operation.ADD_VALUE);
    }

    private static void mod(ServerPlayer p, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(id);
        if (amount != 0) inst.addTransientModifier(new AttributeModifier(id, amount, op));
    }
}
