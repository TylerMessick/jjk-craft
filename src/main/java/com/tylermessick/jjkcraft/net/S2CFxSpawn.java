package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C_FxSpawn: a one-shot client effect. {@code kind} picks the effect, {@code entity}/{@code other} anchor it,
 * {@code x,y,z} place it, {@code a,b} are effect-specific numbers, {@code seed} keeps randomness identical on every client.
 */
public record S2CFxSpawn(String kind, int entity, int other, double x, double y, double z, float a, float b, int seed)
        implements CustomPacketPayload {
    public static final Type<S2CFxSpawn> TYPE = new Type<>(JjkCraft.id("fx_spawn"));
    public static final StreamCodec<ByteBuf, S2CFxSpawn> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public S2CFxSpawn decode(ByteBuf buf) {
            return new S2CFxSpawn(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readInt());
        }

        @Override
        public void encode(ByteBuf buf, S2CFxSpawn p) {
            ByteBufCodecs.STRING_UTF8.encode(buf, p.kind());
            ByteBufCodecs.VAR_INT.encode(buf, p.entity());
            ByteBufCodecs.VAR_INT.encode(buf, p.other());
            buf.writeDouble(p.x()).writeDouble(p.y()).writeDouble(p.z());
            buf.writeFloat(p.a()).writeFloat(p.b()).writeInt(p.seed());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
