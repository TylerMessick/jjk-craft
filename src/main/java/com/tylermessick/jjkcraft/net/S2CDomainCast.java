package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S2C_DomainCast: {@code caster} began a Domain Expansion of {@code domainId}; every client tracking the caster starts
 * that domain's hand sign (the sign differs per domain, so the move's own anim cannot name it).
 */
public record S2CDomainCast(int caster, String domainId, int seed) implements CustomPacketPayload {
    public static final Type<S2CDomainCast> TYPE = new Type<>(JjkCraft.id("domain_cast"));
    public static final StreamCodec<ByteBuf, S2CDomainCast> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, S2CDomainCast::caster, ByteBufCodecs.STRING_UTF8, S2CDomainCast::domainId,
            ByteBufCodecs.INT, S2CDomainCast::seed, S2CDomainCast::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
