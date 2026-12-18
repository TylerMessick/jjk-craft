package com.tylermessick.jjkcraft.hub;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.entity.curse.FingerBearer;
import com.tylermessick.jjkcraft.hub.detention.Detention;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /jjk hub ...: admin and smoke-test controls for Jujutsu High, missions, exams and the Detention Center. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class HubCommand {
    private HubCommand() {}

    @SubscribeEvent
    static void onRegister(RegisterCommandsEvent e) {
        register(e.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("jjk").then(Commands.literal("hub").requires(s -> s.hasPermission(2))
                .then(Commands.literal("place").executes(c -> place(c, null))
                        .then(Commands.literal("here").executes(c -> place(c, BlockPos.containing(c.getSource().getPosition())))))
                .then(Commands.literal("restock").executes(c -> HubSite.get(c.getSource().getServer()).restock(c.getSource().getServer().overworld())))
                .then(Commands.literal("tp").then(Commands.argument("marker", StringArgumentType.word()).executes(HubCommand::tp)))
                .then(Commands.literal("board").executes(c -> { Missions.open(c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("mission")
                        .then(Commands.literal("take").then(Commands.argument("index", IntegerArgumentType.integer(0, 7))
                                .executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException(); Missions.refresh(p);
                                    boolean ok = Missions.take(p, IntegerArgumentType.getInteger(c, "index")); HubNet.syncHud(p); return ok ? 1 : 0; })))
                        .then(Commands.literal("progress").then(Commands.argument("n", IntegerArgumentType.integer(0, 99))
                                .executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException(); p.getData(HubReg.HUB).progress = IntegerArgumentType.getInteger(c, "n");
                                    HubNet.syncHud(p); return 1; })))
                        .then(Commands.literal("turnin").executes(c -> Missions.turnIn(c.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.literal("reroll").executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException();
                            p.getData(HubReg.HUB).offerDay = -1; p.getData(HubReg.HUB).active = -1; Missions.refresh(p); HubNet.syncHud(p); return 1; })))
                .then(Commands.literal("xp").then(Commands.argument("amount", LongArgumentType.longArg(0))
                        .executes(c -> { Progression.addXp(c.getSource().getPlayerOrException(), LongArgumentType.getLong(c, "amount")); return 1; })))
                .then(Commands.literal("exam").executes(HubCommand::exam))
                .then(Commands.literal("detention")
                        .then(Commands.literal("enter").executes(HubCommand::enter))
                        .then(Commands.literal("shift").executes(HubCommand::shift))
                        .then(Commands.literal("look").then(Commands.argument("room", StringArgumentType.word()).executes(HubCommand::look))))
                .then(Commands.literal("bearer")
                        .then(Commands.literal("hp").then(Commands.argument("pct", IntegerArgumentType.integer(1, 100)).executes(HubCommand::bearerHp)))
                        .then(Commands.literal("sever").then(Commands.argument("limb", IntegerArgumentType.integer(0, 3)).executes(HubCommand::sever))))
                .then(Commands.literal("ledger").then(Commands.literal("reset").executes(c -> {
                    FingerLedger.get(c.getSource().getServer()).reset(); return 1; })))));
    }

    private static int place(CommandContext<CommandSourceStack> c, BlockPos at) {
        HubSite s = HubSite.get(c.getSource().getServer());
        s.place(c.getSource().getServer().overworld(), at);
        c.getSource().sendSuccess(() -> Component.literal("Tokyo Jujutsu High at " + s.origin().toShortString()), true);
        return 1;
    }

    private static int tp(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        HubSite s = HubSite.get(c.getSource().getServer());
        if (!s.placed()) return 0;
        BlockPos m = s.marker(StringArgumentType.getString(c, "marker"));
        p.teleportTo(c.getSource().getServer().overworld(), m.getX() + 0.5, m.getY(), m.getZ() + 0.5, p.getYRot(), p.getXRot());
        return 1;
    }

    private static int exam(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ExaminerEntity ex = null;
        for (ExaminerEntity e : p.serverLevel().getEntitiesOfClass(ExaminerEntity.class, p.getBoundingBox().inflate(48))) ex = e;
        if (ex == null) return 0;
        String due = Progression.examDue(p.getData(ModAttachments.SORCERER));
        return due != null && Exams.start(p, ex, due) ? 1 : 0;
    }

    private static int enter(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Detention d = Detention.get(p.server);
        Detention.Instance i = d.forGate(p.blockPosition());
        Detention.enter(p, i);
        return 1;
    }

    private static Detention.Instance here(ServerPlayer p) {
        return p.level().dimension() == Detention.DIM ? Detention.get(p.server).at(p.blockPosition()) : null;
    }

    private static int shift(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Detention.Instance i = here(p);
        if (i == null) return 0;
        var changed = Detention.shift((ServerLevel) p.level(), i, java.util.List.of(p));
        Detention.get(p.server).setDirty();
        JjkCraft.LOG.info("SMOKE detention shift changed rooms {} types {}", changed, java.util.Arrays.toString(i.types));
        return changed.size();
    }

    /** Stands in the hall facing the doorway to the room of the given type (or "lair"), for screenshots. */
    private static int look(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Detention.Instance i = here(p);
        if (i == null) return 0;
        String name = StringArgumentType.getString(c, "room");
        int slot = -1;
        if (name.matches("\\d")) slot = Integer.parseInt(name);
        else for (int s = 0; s < 9; s++) if (com.tylermessick.jjkcraft.hub.detention.Rooms.NAMES[i.types[s]].equals(name)) slot = s;
        if (slot < 0) return 0;
        Vec3 c0 = i.roomCenter(slot);
        p.teleportTo((ServerLevel) p.level(), c0.x, c0.y, c0.z, p.getYRot(), p.getXRot());
        return 1;
    }

    private static FingerBearer bearer(ServerPlayer p) {
        FingerBearer b = null;
        for (FingerBearer e : p.serverLevel().getEntitiesOfClass(FingerBearer.class, p.getBoundingBox().inflate(64))) b = e;
        return b;
    }

    private static int bearerHp(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        FingerBearer b = bearer(c.getSource().getPlayerOrException());
        if (b == null) return 0;
        b.setHealth(b.getMaxHealth() * IntegerArgumentType.getInteger(c, "pct") / 100f);
        return 1;
    }

    private static int sever(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        FingerBearer b = bearer(c.getSource().getPlayerOrException());
        if (b == null) return 0;
        b.sever(IntegerArgumentType.getInteger(c, "limb"));
        return 1;
    }
}
