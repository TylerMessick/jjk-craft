package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C_CastEnd{caster, moveId, reason}: a cast or toggle ended (finished, interrupted, toggled off, out of CE, cleanup). */
public record S2CCastEnd(int caster, String moveId, int reason) implements CustomPacketPayload {
    public static final int FINISHED = 0, INTERRUPTED = 1, TOGGLED_OFF = 2, OUT_OF_CE = 3, CLEANUP = 4;
    public static final Type<S2CCastEnd> TYPE = new Type<>(JjkCraft.id("cast_end"));
    public static final StreamCodec<ByteBuf, S2CCastEnd> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, S2CCastEnd::caster,
            ByteBufCodecs.STRING_UTF8, S2CCastEnd::moveId,
            ByteBufCodecs.VAR_INT, S2CCastEnd::reason,
            S2CCastEnd::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
