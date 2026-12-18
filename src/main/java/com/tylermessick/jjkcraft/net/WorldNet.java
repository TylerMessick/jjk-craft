package com.tylermessick.jjkcraft.net;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** M4 world payloads (registered from Net). */
public final class WorldNet {
    private WorldNet() {}

    static void register(PayloadRegistrar r) {
        r.playToClient(S2CNegativeEnergy.TYPE, S2CNegativeEnergy.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.world.WorldClient.onNegativeEnergy(p)));
    }
}
