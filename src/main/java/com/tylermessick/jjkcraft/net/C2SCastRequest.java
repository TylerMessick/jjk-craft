package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * C2S_CastRequest{slot, phase press|release, hold, look, targetId?} (Build spec section 5). The server resolves the slot
 * to a move from its own copy of the technique; {@code hold} picks the hold variant (the client decides tap vs hold by
 * hold time). targetId is the entity under the crosshair, or -1.
 */
public record C2SCastRequest(String slot, int phase, boolean hold, float lx, float ly, float lz, int targetId) implements CustomPacketPayload {
    public static final int PRESS = 0, RELEASE = 1;
    public static final Type<C2SCastRequest> TYPE = new Type<>(JjkCraft.id("cast_request"));
    public static final StreamCodec<ByteBuf, C2SCastRequest> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public C2SCastRequest decode(ByteBuf b) {
            return new C2SCastRequest(ByteBufCodecs.stringUtf8(8).decode(b), b.readByte(), b.readBoolean(),
                    b.readFloat(), b.readFloat(), b.readFloat(), ByteBufCodecs.VAR_INT.decode(b));
        }

        @Override
        public void encode(ByteBuf b, C2SCastRequest p) {
            ByteBufCodecs.stringUtf8(8).encode(b, p.slot());
            b.writeByte(p.phase());
            b.writeBoolean(p.hold());
            b.writeFloat(p.lx()).writeFloat(p.ly()).writeFloat(p.lz());
            ByteBufCodecs.VAR_INT.encode(b, p.targetId());
        }
    };

    public Vec3 look() {
        return new Vec3(lx, ly, lz);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
