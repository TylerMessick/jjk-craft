package com.tylermessick.jjkcraft.item.strawdoll;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/** Data component on a Remnant: whose scrap it is (entity UUID) and the name it had when it was torn off. */
public record RemnantLink(UUID target, String name) {
    public static final Codec<RemnantLink> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("target").forGetter(RemnantLink::target),
            Codec.STRING.fieldOf("name").forGetter(RemnantLink::name)).apply(i, RemnantLink::new));

    public static final StreamCodec<ByteBuf, RemnantLink> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, RemnantLink::target,
            ByteBufCodecs.STRING_UTF8, RemnantLink::name,
            RemnantLink::new);
}
