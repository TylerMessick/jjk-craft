package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.world.NegativeEnergy;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C: the Negative Energy value of the chunk the player stands in, with its parts, for the F3 readout. */
public record S2CNegativeEnergy(int value, int villagers, int deaths, int night, int structures, int relief, boolean pinned)
        implements CustomPacketPayload {
    public static final Type<S2CNegativeEnergy> TYPE = new Type<>(JjkCraft.id("negative_energy"));
    public static final StreamCodec<ByteBuf, S2CNegativeEnergy> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeShort(p.value);
        buf.writeShort(p.villagers);
        buf.writeShort(p.deaths);
        buf.writeShort(p.night);
        buf.writeShort(p.structures);
        buf.writeShort(p.relief);
        buf.writeBoolean(p.pinned);
    }, buf -> new S2CNegativeEnergy(buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(), buf.readShort(),
            buf.readShort(), buf.readBoolean()));

    public static S2CNegativeEnergy of(NegativeEnergy.Breakdown b) {
        return new S2CNegativeEnergy(b.value(), b.villagers(), b.deaths(), b.night(), b.structures(), b.relief(), b.pinned());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
