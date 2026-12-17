package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Payload registration, protocol version 1 (Build spec section 5). Client handlers live in ClientNet. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class Net {
    private Net() {}

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(SorcererSync.TYPE, SorcererSync.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.ClientNet.onSync(p)));
        r.playToClient(TrackedState.TYPE, TrackedState.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.ClientNet.onTracked(p)));
    }
}
