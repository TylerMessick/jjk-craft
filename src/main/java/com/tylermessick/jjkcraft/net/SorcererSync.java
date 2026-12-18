package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** S2C_SorcererSync: the owner's full SorcererData plus derived max CE and Control (for move costs) and the server's game time. */
public record SorcererSync(CompoundTag data, float maxCe, float control, long serverTime) implements CustomPacketPayload {
    public static final Type<SorcererSync> TYPE = new Type<>(JjkCraft.id("sorcerer_sync"));
    public static final StreamCodec<ByteBuf, SorcererSync> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, SorcererSync::data,
            ByteBufCodecs.FLOAT, SorcererSync::maxCe,
            ByteBufCodecs.FLOAT, SorcererSync::control,
            ByteBufCodecs.VAR_LONG, SorcererSync::serverTime,
            SorcererSync::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
