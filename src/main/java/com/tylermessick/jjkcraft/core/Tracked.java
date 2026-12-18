package com.tylermessick.jjkcraft.core;

import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends the visible-to-others slice of a sorcerer (aura, Zone, Infinity, reinforcement) to the player and its trackers. */
public final class Tracked {
    private Tracked() {}

    public static TrackedState state(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        long now = p.level().getGameTime();
        int flags = (d.inZone(now) ? TrackedState.ZONE : 0) | (d.infinityOn ? TrackedState.INFINITY : 0)
                | (d.reinforcing ? TrackedState.REINFORCING : 0)
                | (d.simpleDomainOn ? TrackedState.SIMPLE_DOMAIN : 0) | (d.amplificationOn ? TrackedState.AMPLIFICATION : 0)
                | (com.tylermessick.jjkcraft.domain.Rct.healing(p) ? TrackedState.RCT : 0);
        float aura = d.origin.hasCe() ? GameData.grade(d.gradeIndex).output() : 0f;
        return new TrackedState(p.getId(), aura, flags);
    }

    public static void mark(ServerPlayer p) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, state(p));
    }

    public static void sendTo(ServerPlayer viewer, ServerPlayer about) {
        PacketDistributor.sendToPlayer(viewer, state(about));
    }
}
