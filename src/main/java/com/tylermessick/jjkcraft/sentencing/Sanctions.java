package com.tylermessick.jjkcraft.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What a guilty verdict leaves behind. Confiscation: the defendant's technique is taken for the rest of the fight
 * (SorcererData.sealedUntil; lifted once they have been out of combat for 30 s, never before 60 s, at most 5 min).
 * A mob loses its strength for 60 s instead. Death Penalty: the prosecutor may draw the Executioner's Sword against
 * the convicted for {@link #CONVICTION_T} ticks.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Sanctions {
    private Sanctions() {}

    public static final int CONFISCATION_MIN_T = 1200, CONFISCATION_MAX_T = 6000, CALM_T = 600, CONVICTION_T = 2400;
    static final String SINCE = "jjkcraft_confiscated_since";

    public record Conviction(UUID convicted, long until) {}

    private static final Map<UUID, Conviction> CONVICTIONS = new HashMap<>();

    public static void init() {
        var prev = CastPipeline.GATE;
        CastPipeline.GATE = (p, m) -> {
            Reject r = prev.apply(p, m);
            if (r != Reject.NONE) return r;
            return p.getData(ModAttachments.SORCERER).sealedUntil > p.level().getGameTime() ? Reject.LOCKED : Reject.NONE;
        };
    }

    public static void confiscate(LivingEntity e, long now) {
        if (e instanceof ServerPlayer p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            d.sealedUntil = now + CONFISCATION_MAX_T;
            p.getPersistentData().putLong(SINCE, now);
            CastPipeline.cleanup(p, false);
            p.displayClientMessage(Component.translatable("jjkcraft.trial.confiscated").withStyle(ChatFormatting.DARK_RED), false);
            CeSystem.sync(p, true);
        } else {
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, CONFISCATION_MIN_T, 9));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CONFISCATION_MIN_T, 1));
        }
    }

    public static boolean confiscated(Player p) {
        return p.getData(ModAttachments.SORCERER).sealedUntil > p.level().getGameTime() && p.getPersistentData().contains(SINCE);
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        if (!p.getPersistentData().contains(SINCE)) return;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        long now = p.level().getGameTime(), since = p.getPersistentData().getLong(SINCE);
        boolean calm = now - d.lastCombatTick >= CALM_T;
        if (d.sealedUntil <= now || (now - since >= CONFISCATION_MIN_T && calm)) {
            d.sealedUntil = 0;
            p.getPersistentData().remove(SINCE);
            p.displayClientMessage(Component.translatable("jjkcraft.trial.returned").withStyle(ChatFormatting.GRAY), true);
            CeSystem.sync(p, true);
        }
    }

    public static void convict(Entity prosecutor, Entity convicted, long now) {
        CONVICTIONS.put(prosecutor.getUUID(), new Conviction(convicted.getUUID(), now + CONVICTION_T));
    }

    @Nullable
    public static Conviction conviction(Entity prosecutor) {
        Conviction c = CONVICTIONS.get(prosecutor.getUUID());
        if (c == null) return null;
        if (c.until() < prosecutor.level().getGameTime()) {
            CONVICTIONS.remove(prosecutor.getUUID());
            return null;
        }
        return c;
    }

    public static void clearConviction(Entity prosecutor) {
        CONVICTIONS.remove(prosecutor.getUUID());
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        CONVICTIONS.clear();
    }
}
