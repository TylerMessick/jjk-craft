package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.domain.Clash;
import com.tylermessick.jjkcraft.domain.DomainManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** M3 domain payloads (S2C_DomainState, S2C_ClashState, C2S_ClashPress, plus the core's sign and barrier-hit). Owned by the domain core. */
public final class DomainNet {
    private DomainNet() {}

    static void register(PayloadRegistrar r) {
        r.playToClient(S2CDomainState.TYPE, S2CDomainState.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.domain.ClientDomainState.apply(p)));
        r.playToClient(S2CClashState.TYPE, S2CClashState.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.domain.ClientClash.apply(p)));
        r.playToClient(S2CDomainCast.TYPE, S2CDomainCast.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.domain.DomainClient.onCast(p)));
        r.playToServer(C2SClashPress.TYPE, C2SClashPress.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) Clash.onPress(sp, p.clientTick());
        }));
        r.playToServer(C2SBarrierHit.TYPE, C2SBarrierHit.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) DomainManager.onMeleeBarrier(sp, p.barrierId());
        }));
    }
}
