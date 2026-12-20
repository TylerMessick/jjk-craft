package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** M5-b payloads (Cursed Speech strain and silence, the Curse Roster, Overtime, Sleep's blackout), registered from Net. */
public final class TechBNet {
    private TechBNet() {}

    /** S2C to one player: {@code kind} STATE = the owner HUD state tag, BLACKOUT = black out the screen for tag "t" ticks. */
    public record S2CTechB(int kind, CompoundTag tag) implements CustomPacketPayload {
        public static final int STATE = 0, BLACKOUT = 1;
        public static final Type<S2CTechB> TYPE = new Type<>(JjkCraft.id("techb"));
        public static final StreamCodec<ByteBuf, S2CTechB> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, S2CTechB::kind,
                ByteBufCodecs.COMPOUND_TAG, S2CTechB::tag,
                S2CTechB::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    static void register(PayloadRegistrar r) {
        r.playToClient(S2CTechB.TYPE, S2CTechB.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.techb.TechBClient.onState(p)));
    }
}
