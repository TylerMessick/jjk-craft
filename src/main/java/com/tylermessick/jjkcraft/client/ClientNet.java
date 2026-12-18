package com.tylermessick.jjkcraft.client;

import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.fx.ClientFx;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.net.S2CCinematicEnd;
import com.tylermessick.jjkcraft.net.S2CCinematicStart;
import com.tylermessick.jjkcraft.net.S2CFxSpawn;
import com.tylermessick.jjkcraft.net.SorcererSync;
import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Map;

/** Client side of the payloads. Only ever loaded on the client. */
public final class ClientNet {
    private ClientNet() {}

    public static float maxCe;
    /** The owner's grade Control (move cost reduction), from the last sync. */
    public static float control;
    public static long serverTimeAtSync;
    public static long clientTickAtSync;
    public static final Map<Integer, TrackedState> TRACKED = new HashMap<>();

    public static void onSync(SorcererSync p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.getData(ModAttachments.SORCERER).deserializeNBT(mc.player.registryAccess(), p.data());
        maxCe = p.maxCe();
        control = p.control();
        serverTimeAtSync = p.serverTime();
        clientTickAtSync = mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static void onTracked(TrackedState p) {
        TRACKED.put(p.entityId(), p);
    }

    public static TrackedState tracked(int entityId) {
        return TRACKED.get(entityId);
    }

    public static void onFx(S2CFxSpawn p) {
        ClientFx.spawn(p);
        com.tylermessick.jjkcraft.client.twoclient.TwoClient.onFx(p);
    }

    public static void onCinematicStart(S2CCinematicStart p) {
        CinematicDirector.start(p);
    }

    public static void onCinematicEnd(S2CCinematicEnd p) {
        CinematicDirector.end(p);
    }

    public static void clear() {
        TRACKED.clear();
        maxCe = 0;
    }
}
