package com.tylermessick.jjkcraft.world;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.net.S2CNegativeEnergy;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Game-bus wiring for the Negative Energy map: deaths raise it, and each player gets the value under them for F3. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class WorldEvents {
    private WorldEvents() {}

    private static final Map<UUID, S2CNegativeEnergy> SENT = new HashMap<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDeath(LivingDeathEvent e) {
        LivingEntity v = e.getEntity();
        if (e.isCanceled() || !(v.level() instanceof ServerLevel l)) return;
        if (v instanceof Player || v instanceof Villager) NegativeEnergy.addDeath(l, v.blockPosition());
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 3) return;
        NegativeEnergy.Breakdown b = NegativeEnergy.breakdown(p.serverLevel(), p.blockPosition());
        S2CNegativeEnergy msg = S2CNegativeEnergy.of(b);
        if (!msg.equals(SENT.get(p.getUUID()))) {
            SENT.put(p.getUUID(), msg);
            PacketDistributor.sendToPlayer(p, msg);
        }
    }

    /** Sends the readout now (after a debug change), whatever was sent before. */
    public static void resend(ServerPlayer p) {
        SENT.remove(p.getUUID());
        S2CNegativeEnergy msg = S2CNegativeEnergy.of(NegativeEnergy.breakdown(p.serverLevel(), p.blockPosition()));
        SENT.put(p.getUUID(), msg);
        PacketDistributor.sendToPlayer(p, msg);
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        SENT.remove(e.getEntity().getUUID());
    }
}
