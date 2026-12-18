package com.tylermessick.jjkcraft.net;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C2S_ToggleState: a held or toggled state key changed (CE Reinforcement now; Infinity, Simple Domain and more later). */
public record C2SToggleState(int state, boolean on) implements CustomPacketPayload {
    public static final int REINFORCE = 0;
    /** M3 states. 1-5 go to domain.CounterInput (Simple Domain, Amplification, RCT); 6 goes to domain.DomainInput. */
    public static final int SIMPLE_DOMAIN = 1, AMPLIFICATION = 2, RCT = 3, RCT_CLEANSE = 4, BURNOUT_CLEAR = 5, DOMAIN = 6;
    public static final Type<C2SToggleState> TYPE = new Type<>(JjkCraft.id("toggle_state"));
    public static final StreamCodec<ByteBuf, C2SToggleState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, C2SToggleState::state, ByteBufCodecs.BOOL, C2SToggleState::on, C2SToggleState::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
