package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** S2C_CinematicStart{id, caster, participants, seed, mode, startTick}. mode 0 = FULL, 1 = SHORT. */
public record S2CCinematicStart(String id, int caster, List<Integer> participants, int seed, int mode, long startTick)
        implements CustomPacketPayload {
    public static final Type<S2CCinematicStart> TYPE = new Type<>(JjkCraft.id("cinematic_start"));
    public static final StreamCodec<ByteBuf, S2CCinematicStart> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, S2CCinematicStart::id,
            ByteBufCodecs.VAR_INT, S2CCinematicStart::caster,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), S2CCinematicStart::participants,
            ByteBufCodecs.INT, S2CCinematicStart::seed,
            ByteBufCodecs.VAR_INT, S2CCinematicStart::mode,
            ByteBufCodecs.VAR_LONG, S2CCinematicStart::startTick,
            S2CCinematicStart::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
