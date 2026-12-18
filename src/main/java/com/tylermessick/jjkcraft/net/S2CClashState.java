package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C_ClashState: a Domain Clash the receiver is a caster in. Side A pushes the bar toward +100, side B toward -100.
 * Beats fall at startTick + k * beatT (k = 1..beats), server game time; the client draws them against its
 * Keys.serverTickEstimate so the pulses it shows line up with the window the server judges.
 * lastA / lastB: the beat index of the side's latest clean press (positive) or miss (negative), 0 = none yet.
 * winner: -1 running, 0 A won, 1 B won, 2 tie (both collapse).
 */
public record S2CClashState(int clashId, int aCaster, int bCaster, String aDomain, String bDomain, int aRefinement,
                            int bRefinement, float bar, long startTick, int beatT, int beats, int window, int lastA,
                            int lastB, int winner) implements CustomPacketPayload {
    public static final Type<S2CClashState> TYPE = new Type<>(JjkCraft.id("clash_state"));
    public static final StreamCodec<FriendlyByteBuf, S2CClashState> STREAM_CODEC =
            CustomPacketPayload.codec(S2CClashState::write, S2CClashState::read);

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(clashId);
        b.writeVarInt(aCaster);
        b.writeVarInt(bCaster);
        b.writeUtf(aDomain);
        b.writeUtf(bDomain);
        b.writeVarInt(aRefinement);
        b.writeVarInt(bRefinement);
        b.writeFloat(bar);
        b.writeVarLong(startTick);
        b.writeVarInt(beatT);
        b.writeVarInt(beats);
        b.writeVarInt(window);
        b.writeInt(lastA);
        b.writeInt(lastB);
        b.writeInt(winner);
    }

    private static S2CClashState read(FriendlyByteBuf b) {
        return new S2CClashState(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt(),
                b.readVarInt(), b.readFloat(), b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readInt(),
                b.readInt(), b.readInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
