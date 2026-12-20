package com.tylermessick.jjkcraft.vow;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.tylermessick.jjkcraft.JjkCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Vow payloads (bind / drop from the Vows screen, open the screen, a break flash for the HUD) and /jjk vow. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class VowNet {
    private VowNet() {}

    public record C2SVowAction(int action, String id, String param) implements CustomPacketPayload {
        public static final int BIND = 0, DROP = 1;
        public static final Type<C2SVowAction> TYPE = new Type<>(JjkCraft.id("vow_action"));
        public static final StreamCodec<ByteBuf, C2SVowAction> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, C2SVowAction::action, ByteBufCodecs.STRING_UTF8, C2SVowAction::id,
                ByteBufCodecs.STRING_UTF8, C2SVowAction::param, C2SVowAction::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** kind 0 = open the Vows screen, 1 = a vow just broke (id). */
    public record S2CVow(int kind, String id) implements CustomPacketPayload {
        public static final Type<S2CVow> TYPE = new Type<>(JjkCraft.id("vow_event"));
        public static final StreamCodec<ByteBuf, S2CVow> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, S2CVow::kind, ByteBufCodecs.STRING_UTF8, S2CVow::id, S2CVow::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToServer(C2SVowAction.TYPE, C2SVowAction.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            VowSystem.Result res = p.action() == C2SVowAction.BIND ? VowSystem.bind(sp, p.id(), p.param()) : VowSystem.drop(sp, p.id());
            if (res != VowSystem.Result.OK) sp.displayClientMessage(Component.translatable("jjkcraft.vow.result." + res.name().toLowerCase()), true);
        }));
        r.playToClient(S2CVow.TYPE, S2CVow.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.vow.VowClient.onEvent(p)));
    }

    static void sendBroken(ServerPlayer p, String id) {
        if (p.connection != null && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) PacketDistributor.sendToPlayer(p, new S2CVow(1, id));
    }

    public static void open(ServerPlayer p) {
        if (p.connection != null && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) PacketDistributor.sendToPlayer(p, new S2CVow(0, ""));
    }

    /** /jjk vow [list | open | bind <id> [param] | drop <id>] */
    @EventBusSubscriber(modid = JjkCraft.MOD_ID)
    public static final class Command {
        private Command() {}

        @SubscribeEvent
        static void onCommands(RegisterCommandsEvent e) {
            LiteralArgumentBuilder<CommandSourceStack> vow = Commands.literal("vow")
                    .executes(c -> { open(c.getSource().getPlayerOrException()); return 1; })
                    .then(Commands.literal("open").executes(c -> { open(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("list").executes(c -> list(c.getSource())))
                    .then(Commands.literal("bind").then(Commands.argument("id", StringArgumentType.word())
                            .suggests((c, b) -> SharedSuggestionProvider.suggest(Vows.ids(), b))
                            .executes(c -> bind(c.getSource(), StringArgumentType.getString(c, "id"), ""))
                            .then(Commands.argument("param", StringArgumentType.word())
                                    .executes(c -> bind(c.getSource(), StringArgumentType.getString(c, "id"), StringArgumentType.getString(c, "param"))))))
                    .then(Commands.literal("drop").then(Commands.argument("id", StringArgumentType.word())
                            .suggests((c, b) -> SharedSuggestionProvider.suggest(Vows.ids(), b))
                            .executes(c -> {
                                VowSystem.Result r = VowSystem.drop(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"));
                                c.getSource().sendSuccess(() -> Component.literal("vow drop: " + r), false);
                                return r == VowSystem.Result.OK ? 1 : 0;
                            })))
                    .then(Commands.literal("unlock").requires(s -> s.hasPermission(2)).executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        p.getData(com.tylermessick.jjkcraft.core.ModAttachments.SORCERER).vowLockUntil = 0;
                        com.tylermessick.jjkcraft.core.CeSystem.sync(p, true);
                        return 1;
                    }));
            e.getDispatcher().register(Commands.literal("jjk").then(vow));
        }

        static int bind(CommandSourceStack s, String id, String param) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
            VowSystem.Result r = VowSystem.bind(s.getPlayerOrException(), id, param);
            s.sendSuccess(() -> Component.literal("vow bind " + id + (param.isEmpty() ? "" : " " + param) + ": " + r), false);
            return r == VowSystem.Result.OK ? 1 : 0;
        }

        static int list(CommandSourceStack s) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
            ServerPlayer p = s.getPlayerOrException();
            var d = p.getData(com.tylermessick.jjkcraft.core.ModAttachments.SORCERER);
            long now = p.level().getGameTime();
            StringBuilder b = new StringBuilder("vows:");
            for (var v : d.vows) b.append(' ').append(v.id()).append(v.param().isEmpty() ? "" : "(" + v.param() + ")").append(" since ").append(now - v.since()).append('t');
            if (d.vowLockUntil > now) b.append(" | LOCKED ").append(d.vowLockUntil - now).append('t');
            s.sendSuccess(() -> Component.literal(b.toString()), false);
            return d.vows.size();
        }
    }
}
