package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C2S_ClashPress: the domain key went down during a Domain Clash. Carries the client's estimate of server game time at
 * the press (Keys.serverTickEstimate), so the beat is judged by when the player pressed, not when the packet arrived.
 */
public record C2SClashPress(long clientTick) implements CustomPacketPayload {
    public static final Type<C2SClashPress> TYPE = new Type<>(JjkCraft.id("clash_press"));
    public static final StreamCodec<ByteBuf, C2SClashPress> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, C2SClashPress::clientTick, C2SClashPress::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
