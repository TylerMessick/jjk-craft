package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C_DomainState: the domain the receiving client is part of (as owner or occupant), or phase NONE when it ends.
 * Center is in the receiver's current dimension (the instance cell once BUILDING). Ticks are server game time.
 * Owned by the domain core; read on the client through ClientDomainState.
 */
public record S2CDomainState(int phase, String domainId, String interior, int ownerEntityId,
                             double cx, double cy, double cz, float radius, long startTick, long endTick)
        implements CustomPacketPayload {
    public static final int NONE = 0, CASTING = 1, CLASH = 2, BUILDING = 3, ACTIVE = 4, COLLAPSE = 5;

    public static final Type<S2CDomainState> TYPE = new Type<>(JjkCraft.id("domain_state"));
    public static final StreamCodec<FriendlyByteBuf, S2CDomainState> STREAM_CODEC =
            CustomPacketPayload.codec(S2CDomainState::write, S2CDomainState::read);

    public static S2CDomainState none() {
        return new S2CDomainState(NONE, "", "", -1, 0, 0, 0, 0, 0, 0);
    }

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(phase);
        b.writeUtf(domainId);
        b.writeUtf(interior);
        b.writeVarInt(ownerEntityId);
        b.writeDouble(cx);
        b.writeDouble(cy);
        b.writeDouble(cz);
        b.writeFloat(radius);
        b.writeVarLong(startTick);
        b.writeVarLong(endTick);
    }

    private static S2CDomainState read(FriendlyByteBuf b) {
        return new S2CDomainState(b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readDouble(), b.readDouble(),
                b.readDouble(), b.readFloat(), b.readVarLong(), b.readVarLong());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
