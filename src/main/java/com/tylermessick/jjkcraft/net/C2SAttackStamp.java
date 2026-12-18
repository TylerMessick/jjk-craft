package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C2S_AttackStamp: the client's estimate of server game time at the moment the attack key went down (Black Flash ping compensation). */
public record C2SAttackStamp(long clientTick) implements CustomPacketPayload {
    public static final Type<C2SAttackStamp> TYPE = new Type<>(JjkCraft.id("attack_stamp"));
    public static final StreamCodec<ByteBuf, C2SAttackStamp> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, C2SAttackStamp::clientTick, C2SAttackStamp::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
