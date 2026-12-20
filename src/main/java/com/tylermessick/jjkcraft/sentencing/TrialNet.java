package com.tylermessick.jjkcraft.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/** Trial payloads: the court's state to everyone in the courtroom, answers from the Trial screen. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class TrialNet {
    private TrialNet() {}

    /**
     * phase: Trial.READ..DONE, or -1 = the court is gone. evidence: up to 6 lines "kind|count|amount|provoked|note".
     * verdict: -1 until the verdict, else Court.Verdict ordinal. deadline: server tick the current phase ends (answers).
     */
    public record S2CTrial(int phase, double cx, double cy, double cz, float ax, float az, int ownerId, int defendantId, int judgeId,
                           String charge, List<String> evidence, int defAnswer, int proAnswer, int verdict, long deadline,
                           float score) implements CustomPacketPayload {
        public static final Type<S2CTrial> TYPE = new Type<>(JjkCraft.id("trial_state"));
        public static final StreamCodec<ByteBuf, S2CTrial> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public S2CTrial decode(ByteBuf b) {
                return new S2CTrial(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.DOUBLE.decode(b), ByteBufCodecs.DOUBLE.decode(b),
                        ByteBufCodecs.DOUBLE.decode(b), ByteBufCodecs.FLOAT.decode(b), ByteBufCodecs.FLOAT.decode(b),
                        ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                        ByteBufCodecs.STRING_UTF8.decode(b), ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(8)).decode(b),
                        ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                        ByteBufCodecs.VAR_LONG.decode(b), ByteBufCodecs.FLOAT.decode(b));
            }

            @Override
            public void encode(ByteBuf b, S2CTrial s) {
                ByteBufCodecs.VAR_INT.encode(b, s.phase);
                ByteBufCodecs.DOUBLE.encode(b, s.cx);
                ByteBufCodecs.DOUBLE.encode(b, s.cy);
                ByteBufCodecs.DOUBLE.encode(b, s.cz);
                ByteBufCodecs.FLOAT.encode(b, s.ax);
                ByteBufCodecs.FLOAT.encode(b, s.az);
                ByteBufCodecs.VAR_INT.encode(b, s.ownerId);
                ByteBufCodecs.VAR_INT.encode(b, s.defendantId);
                ByteBufCodecs.VAR_INT.encode(b, s.judgeId);
                ByteBufCodecs.STRING_UTF8.encode(b, s.charge);
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(8)).encode(b, s.evidence);
                ByteBufCodecs.VAR_INT.encode(b, s.defAnswer);
                ByteBufCodecs.VAR_INT.encode(b, s.proAnswer);
                ByteBufCodecs.VAR_INT.encode(b, s.verdict);
                ByteBufCodecs.VAR_LONG.encode(b, s.deadline);
                ByteBufCodecs.FLOAT.encode(b, s.score);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record C2STrialAnswer(int answer) implements CustomPacketPayload {
        public static final Type<C2STrialAnswer> TYPE = new Type<>(JjkCraft.id("trial_answer"));
        public static final StreamCodec<ByteBuf, C2STrialAnswer> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, C2STrialAnswer::answer, C2STrialAnswer::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(S2CTrial.TYPE, S2CTrial.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.sentencing.TrialClient.onState(p)));
        r.playToServer(C2STrialAnswer.TYPE, C2STrialAnswer.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) Trial.answer(sp, p.answer());
        }));
    }

    static S2CTrial state(Trial.Session s, int phase) {
        List<String> ev = new ArrayList<>();
        for (Court.Count c : Court.counts(s.record)) {
            if (ev.size() >= 6) break;
            ev.add(c.kind().name().toLowerCase() + "|" + c.entries() + "|" + Math.round(c.amount()) + "|" + Math.round(c.provokedShare() * 100) + "|"
                    + lastNote(s, c.kind()));
        }
        long deadline = s.phase == Trial.READ ? s.phaseStart + s.readT : s.phase == Trial.ANSWER ? s.phaseStart + s.answerT : s.phaseStart;
        LivingEntity d = s.defendant;
        return new S2CTrial(phase, s.domain.center().x, s.domain.center().y, s.domain.center().z, (float) s.axis.x, (float) s.axis.z,
                s.domain.owner().getId(), d == null ? -1 : d.getId(), s.judge == null ? -1 : s.judge.getId(),
                s.charge == null ? "" : s.charge.kind().name().toLowerCase(), ev, s.defendantAnswer, s.prosecutorAnswer,
                s.phase >= Trial.VERDICT && s.verdict != null ? s.verdict.ordinal() : -1, deadline, s.score);
    }

    static String lastNote(Trial.Session s, ActionLog.Kind k) {
        String n = "";
        for (ActionLog.Entry e : s.record) if (e.kind() == k) n = e.note();
        return n.length() > 40 ? n.substring(0, 40) : n;
    }

    static List<ServerPlayer> audience(Trial.Session s) {
        List<ServerPlayer> out = new ArrayList<>();
        if (s.domain.owner() instanceof ServerPlayer o) out.add(o);
        for (LivingEntity e : s.domain.occupants()) if (e instanceof ServerPlayer p && !out.contains(p)) out.add(p);
        out.removeIf(p -> p instanceof FakePlayer || p.connection == null);
        return out;
    }

    static void broadcast(Trial.Session s) {
        S2CTrial st = state(s, s.phase);
        for (ServerPlayer p : audience(s)) PacketDistributor.sendToPlayer(p, st);
    }

    static void end(Trial.Session s) {
        S2CTrial st = state(s, -1);
        for (ServerPlayer p : audience(s)) PacketDistributor.sendToPlayer(p, st);
    }
}
