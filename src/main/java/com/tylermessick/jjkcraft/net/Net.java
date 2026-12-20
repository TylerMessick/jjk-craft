package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.BlackFlash;
import com.tylermessick.jjkcraft.combat.Reinforcement;
import net.minecraft.server.level.ServerPlayer;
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
        r.playToClient(S2CFxSpawn.TYPE, S2CFxSpawn.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.ClientNet.onFx(p)));
        r.playToClient(S2CCinematicStart.TYPE, S2CCinematicStart.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.ClientNet.onCinematicStart(p)));
        r.playToClient(S2CCinematicEnd.TYPE, S2CCinematicEnd.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.ClientNet.onCinematicEnd(p)));
        r.playToClient(S2CCastStart.TYPE, S2CCastStart.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.cast.CastClient.onStart(p)));
        r.playToClient(S2CCastEnd.TYPE, S2CCastEnd.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.cast.CastClient.onEnd(p)));
        r.playToClient(S2CCastRejected.TYPE, S2CCastRejected.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.cast.CastClient.onRejected(p)));
        r.playToServer(C2SCastRequest.TYPE, C2SCastRequest.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) com.tylermessick.jjkcraft.move.CastPipeline.handle(sp, p);
        }));
        r.playToServer(C2SToggleState.TYPE, C2SToggleState.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            switch (p.state()) {
                case C2SToggleState.REINFORCE -> Reinforcement.set(sp, p.on());
                case C2SToggleState.DOMAIN -> com.tylermessick.jjkcraft.domain.DomainInput.onToggle(sp, p.on());
                default -> com.tylermessick.jjkcraft.domain.CounterInput.onToggle(sp, p.state(), p.on());
            }
        }));
        DomainNet.register(r);
        WorldNet.register(r);
        TechBNet.register(r);
        r.playToServer(C2SAttackStamp.TYPE, C2SAttackStamp.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) BlackFlash.onAttackInput(sp, p.clientTick());
        }));
    }
}
