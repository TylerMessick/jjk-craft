package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C_TrackedState: the small part of a sorcerer that other players see (aura, Zone, Infinity, King's Vessel form). */
public record TrackedState(int entityId, float auraScale, int flags) implements CustomPacketPayload {
    public static final int ZONE = 1, INFINITY = 2, KINGS_VESSEL = 4, REINFORCING = 8;
    public static final Type<TrackedState> TYPE = new Type<>(JjkCraft.id("tracked_state"));
    public static final StreamCodec<ByteBuf, TrackedState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TrackedState::entityId,
            ByteBufCodecs.FLOAT, TrackedState::auraScale,
            ByteBufCodecs.VAR_INT, TrackedState::flags,
            TrackedState::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
