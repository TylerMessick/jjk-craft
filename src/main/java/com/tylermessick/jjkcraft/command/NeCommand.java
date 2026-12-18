package com.tylermessick.jjkcraft.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.world.CurseSpawner;
import com.tylermessick.jjkcraft.world.NegativeEnergy;
import com.tylermessick.jjkcraft.world.WorldEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.stream.Collectors;

/**
 * /jjk ne: read the Negative Energy of the chunk you stand in (with its parts); set (pin) it, clear it, add a death,
 * recount villagers, add or remove a structure source here, or force one curse spawn attempt in front of you.
 */
public final class NeCommand {
    private NeCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("ne").requires(s -> s.hasPermission(2))
                .executes(NeCommand::read)
                .then(Commands.literal("set").then(Commands.argument("value", IntegerArgumentType.integer(0, NegativeEnergy.MAX))
                        .executes(c -> edit(c, (l, p) -> NegativeEnergy.pin(l, p, IntegerArgumentType.getInteger(c, "value"))))))
                .then(Commands.literal("clear").executes(c -> edit(c, NegativeEnergy::clear)))
                .then(Commands.literal("death").executes(c -> edit(c, NegativeEnergy::addDeath)))
                .then(Commands.literal("recount").executes(c -> edit(c, NegativeEnergy::recount)))
                .then(Commands.literal("source")
                        .then(Commands.literal("add").then(Commands.argument("radius", IntegerArgumentType.integer(0, 256))
                                .executes(c -> edit(c, (l, p) -> NegativeEnergy.addSource(l, p, IntegerArgumentType.getInteger(c, "radius"), NegativeEnergy.STRUCTURE)))))
                        .then(Commands.literal("remove").executes(c -> edit(c, NegativeEnergy::removeSource))))
                .then(Commands.literal("spawn").executes(NeCommand::spawn))
                .then(Commands.literal("purge").executes(NeCommand::purge));
    }

    private interface Edit {
        void run(ServerLevel l, BlockPos p);
    }

    private static int edit(CommandContext<CommandSourceStack> c, Edit e) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        e.run(p.serverLevel(), p.blockPosition());
        WorldEvents.resend(p);
        return read(c);
    }

    private static int read(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        NegativeEnergy.Breakdown b = NegativeEnergy.breakdown(p.serverLevel(), p.blockPosition());
        Component tier = Component.translatable(CurseGrades.tierKey(CurseGrades.band(b.value())));
        c.getSource().sendSuccess(() -> b.pinned()
                ? Component.translatable("jjkcraft.ne.cmd_pinned", b.value(), tier)
                : Component.translatable("jjkcraft.ne.cmd", b.value(), tier, b.villagers(), b.deaths(), b.night(), b.structures(), b.relief()), false);
        return b.value();
    }

    /** Removes every curse in the dimension outright (no death, no exorcism): for tests and the smoke scene. */
    private static int purge(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerLevel l = c.getSource().getLevel();
        List<CurseEntity> all = new java.util.ArrayList<>();
        for (var e : l.getAllEntities()) if (e instanceof CurseEntity ce) all.add(ce);
        all.forEach(CurseEntity::discard);
        c.getSource().sendSuccess(() -> Component.literal("Removed " + all.size() + " curses"), false);
        return all.size();
    }

    private static int spawn(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        List<CurseEntity> out = CurseSpawner.tryNear(p.serverLevel(), p, true);
        String names = out.stream().map(CurseEntity::curseId).collect(Collectors.joining(", "));
        int v = NegativeEnergy.value(p.serverLevel(), p.blockPosition());
        com.tylermessick.jjkcraft.JjkCraft.LOG.info("/jjk ne spawn at Negative Energy {}: [{}]", v, names);
        if (out.isEmpty()) c.getSource().sendFailure(Component.translatable("jjkcraft.ne.spawn_none", v));
        else c.getSource().sendSuccess(() -> Component.translatable("jjkcraft.ne.spawned", out.size(), names, v), false);
        return out.size();
    }
}
