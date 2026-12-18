package com.tylermessick.jjkcraft.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;

/** Hub payloads (protocol 1): the board / tracker state to the client, board actions to the server. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class HubNet {
    private HubNet() {}

    /** Everything the board screen and the mission tracker show. open = open the board screen now. */
    public record S2CHubState(boolean open, List<Mission> offers, int active, int progress, int doneMask, long yen,
                              int grade, long xp, long xpNext, String examDue, String exam) implements CustomPacketPayload {
        public static final Type<S2CHubState> TYPE = new Type<>(JjkCraft.id("hub_state"));
        public static final StreamCodec<ByteBuf, S2CHubState> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public S2CHubState decode(ByteBuf b) {
                return new S2CHubState(ByteBufCodecs.BOOL.decode(b), Mission.STREAM_CODEC.apply(ByteBufCodecs.list(8)).decode(b),
                        ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                        ByteBufCodecs.VAR_LONG.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_LONG.decode(b),
                        ByteBufCodecs.VAR_LONG.decode(b), ByteBufCodecs.STRING_UTF8.decode(b), ByteBufCodecs.STRING_UTF8.decode(b));
            }

            @Override
            public void encode(ByteBuf b, S2CHubState s) {
                ByteBufCodecs.BOOL.encode(b, s.open);
                Mission.STREAM_CODEC.apply(ByteBufCodecs.list(8)).encode(b, s.offers);
                ByteBufCodecs.VAR_INT.encode(b, s.active);
                ByteBufCodecs.VAR_INT.encode(b, s.progress);
                ByteBufCodecs.VAR_INT.encode(b, s.doneMask);
                ByteBufCodecs.VAR_LONG.encode(b, s.yen);
                ByteBufCodecs.VAR_INT.encode(b, s.grade);
                ByteBufCodecs.VAR_LONG.encode(b, s.xp);
                ByteBufCodecs.VAR_LONG.encode(b, s.xpNext);
                ByteBufCodecs.STRING_UTF8.encode(b, s.examDue);
                ByteBufCodecs.STRING_UTF8.encode(b, s.exam);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Board buttons: TAKE / ABANDON / TURN_IN an offer by index. */
    public record C2SBoardAction(int action, int index) implements CustomPacketPayload {
        public static final int TAKE = 0, ABANDON = 1, TURN_IN = 2;
        public static final Type<C2SBoardAction> TYPE = new Type<>(JjkCraft.id("board_action"));
        public static final StreamCodec<ByteBuf, C2SBoardAction> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, C2SBoardAction::action, ByteBufCodecs.VAR_INT, C2SBoardAction::index, C2SBoardAction::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(S2CHubState.TYPE, S2CHubState.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.hub.HubClient.onState(p)));
        r.playToServer(C2SBoardAction.TYPE, C2SBoardAction.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) Missions.onAction(sp, p.action(), p.index());
        }));
    }

    public static S2CHubState state(ServerPlayer p, boolean open) {
        HubData h = p.getData(HubReg.HUB);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        String due = Progression.examDue(d);
        return new S2CHubState(open, List.copyOf(h.offers), h.active, h.progress, h.doneMask, h.yen, d.gradeIndex, d.xp,
                GameData.grade(d.gradeIndex).xpNext(), due == null ? "" : due, h.exam);
    }

    public static void openBoard(ServerPlayer p) {
        if (p.connection == null) return;
        PacketDistributor.sendToPlayer(p, state(p, true));
    }

    public static void syncHud(ServerPlayer p) {
        if (p.connection == null || p instanceof net.neoforged.neoforge.common.util.FakePlayer) return;
        PacketDistributor.sendToPlayer(p, state(p, false));
    }
}
