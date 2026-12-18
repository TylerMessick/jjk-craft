package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C_CastRejected{slot, moveId, reason} to the caster only: the client plays a fizzle and flashes the slot. */
public record S2CCastRejected(String slot, String moveId, int reason) implements CustomPacketPayload {
    public static final Type<S2CCastRejected> TYPE = new Type<>(JjkCraft.id("cast_rejected"));
    public static final StreamCodec<ByteBuf, S2CCastRejected> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, S2CCastRejected::slot,
            ByteBufCodecs.STRING_UTF8, S2CCastRejected::moveId,
            ByteBufCodecs.VAR_INT, S2CCastRejected::reason,
            S2CCastRejected::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
