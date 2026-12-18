package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C_CastStart{caster, moveId, seed} (Build spec section 5), to the caster and everyone tracking it: starts the hand
 * sign and lets client VFX share the server's seed. {@code hold} marks the hold variant; {@code toggle} is true when a
 * toggle switched on.
 */
public record S2CCastStart(int caster, String moveId, int seed, boolean hold, boolean toggle) implements CustomPacketPayload {
    public static final Type<S2CCastStart> TYPE = new Type<>(JjkCraft.id("cast_start"));
    public static final StreamCodec<ByteBuf, S2CCastStart> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, S2CCastStart::caster,
            ByteBufCodecs.STRING_UTF8, S2CCastStart::moveId,
            ByteBufCodecs.INT, S2CCastStart::seed,
            ByteBufCodecs.BOOL, S2CCastStart::hold,
            ByteBufCodecs.BOOL, S2CCastStart::toggle,
            S2CCastStart::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
