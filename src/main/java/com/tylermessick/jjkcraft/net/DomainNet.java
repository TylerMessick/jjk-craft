package com.tylermessick.jjkcraft.net;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** M3 domain payloads (S2C_DomainState, S2C_ClashState, C2S_ClashPress). Owned by the domain core. */
public final class DomainNet {
    private DomainNet() {}

    static void register(PayloadRegistrar r) {
        r.playToClient(S2CDomainState.TYPE, S2CDomainState.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.domain.ClientDomainState.apply(p)));
    }
}
