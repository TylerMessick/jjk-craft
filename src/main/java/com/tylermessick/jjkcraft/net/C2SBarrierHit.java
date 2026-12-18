package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C2S_BarrierHit: the attack key went down with the crosshair on a domain barrier's shell (closer than any entity or
 * block). The barrier is a sphere far bigger than any hitbox, so the client picks it and the server checks the reach.
 */
public record C2SBarrierHit(int barrierId) implements CustomPacketPayload {
    public static final Type<C2SBarrierHit> TYPE = new Type<>(JjkCraft.id("barrier_hit"));
    public static final StreamCodec<ByteBuf, C2SBarrierHit> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, C2SBarrierHit::barrierId, C2SBarrierHit::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
