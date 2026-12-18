package com.tylermessick.jjkcraft.core;

import com.tylermessick.jjkcraft.net.SorcererSync;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/** Cursed energy each tick: regen (Build spec section 3), combat tagging, and owner sync on change. */
public final class CeSystem {
    private CeSystem() {}

    public static float maxCe(SorcererData d) {
        return d.origin.hasCe() ? GameData.grade(d.gradeIndex).maxCe() : 0f;
    }

    /** One server tick of CE for {@code p} at level time {@code now}. Pure on the data, so GameTests can drive it. */
    public static void step(Player p, SorcererData d, long now) {
        if (!d.origin.hasCe()) {
            d.ce = 0;
            return;
        }
        Grade g = GameData.grade(d.gradeIndex);
        boolean inDomainNotOwner = com.tylermessick.jjkcraft.domain.DomainManager.inDomainNotOwner(p);
        float regen = CeMath.regenPerTick(g.regen(), d.inCombat(now), d.inZone(now), inDomainNotOwner);
        d.ce = Math.min(g.maxCe(), d.ce + regen);
        if (d.ce < 0) d.ce = 0;
    }

    /** Tries to spend CE; returns false (and spends nothing) if the pool is short. */
    public static boolean spend(SorcererData d, float amount) {
        if (d.ce < amount) return false;
        d.ce -= amount;
        return true;
    }

    public static void markCombat(Player p, long now) {
        p.getData(ModAttachments.SORCERER).lastCombatTick = now;
    }

    public static void serverTick(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        long now = p.level().getGameTime();
        step(p, d, now);
        sync(p, false);
    }

    /** Sends the owner their data when CE moved by a visible amount or any HUD-visible field changed. */
    public static void sync(ServerPlayer p, boolean force) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        long now = p.level().getGameTime();
        int hash = d.visibleHash(now);
        boolean ceMoved = Float.isNaN(d.sentCe) || Math.abs(d.ce - d.sentCe) >= 0.5f
                || (d.ce != d.sentCe && (d.ce == 0 || d.ce >= maxCe(d)));
        if (!force && !ceMoved && hash == d.sentHash) return;
        d.sentCe = d.ce;
        d.sentHash = hash;
        PacketDistributor.sendToPlayer(p, new SorcererSync(d.serializeNBT(p.registryAccess()), maxCe(d), GameData.grade(d.gradeIndex).control(), now));
    }
}
