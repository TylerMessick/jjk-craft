package com.tylermessick.jjkcraft.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.domain.DomainInstance;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * /jjk domain ... (permission 2), for tests, the smoke scene and admins:
 * cast [domain] (expand now, no checks, CE untouched), dummy domain grade pos [yaw] (a training dummy that expands a
 * domain at once: a server-driven caster for clashes), end, endall, time ticks, barrier outer|inner amount,
 * mastery n, info.
 */
public final class DomainCommand {
    private DomainCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("domain").requires(s -> s.hasPermission(2))
                .then(Commands.literal("info").executes(DomainCommand::info))
                .then(Commands.literal("cast").executes(c -> cast(c, null))
                        .then(Commands.argument("domain", StringArgumentType.word()).suggests(DomainCommand::suggest)
                                .executes(c -> cast(c, StringArgumentType.getString(c, "domain")))))
                .then(Commands.literal("dummy").then(Commands.argument("domain", StringArgumentType.word()).suggests(DomainCommand::suggest)
                        .then(Commands.argument("grade", IntegerArgumentType.integer(0, 5))
                                .then(Commands.argument("pos", Vec3Argument.vec3())
                                        .executes(c -> dummy(c, 0f))
                                        .then(Commands.argument("yaw", FloatArgumentType.floatArg(-360, 360))
                                                .executes(c -> dummy(c, FloatArgumentType.getFloat(c, "yaw"))))))))
                .then(Commands.literal("end").executes(DomainCommand::end))
                .then(Commands.literal("endall").executes(c -> {
                    for (DomainInstance i : DomainManager.all()) DomainManager.end(i, DomainInstance.End.COMMAND);
                    return 1;
                }))
                .then(Commands.literal("time").then(Commands.argument("ticks", IntegerArgumentType.integer(1, 72000))
                        .executes(c -> time(c, IntegerArgumentType.getInteger(c, "ticks")))))
                .then(Commands.literal("barrier").then(Commands.argument("side", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"outer", "inner"}, b))
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0, 10000))
                                .executes(c -> barrier(c, StringArgumentType.getString(c, "side"), FloatArgumentType.getFloat(c, "amount"))))))
                .then(Commands.literal("mastery").then(Commands.argument("n", IntegerArgumentType.integer(0, 5))
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            SorcererData d = p.getData(ModAttachments.SORCERER);
                            d.domainMastery = IntegerArgumentType.getInteger(c, "n");
                            CeSystem.sync(p, true);
                            return 1;
                        })));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggest(c.getSource().registryAccess().registryOrThrow(JjkRegistries.DOMAIN).keySet().stream().map(r -> r.getPath()), b);
    }

    private static Optional<DomainDef> def(CommandSourceStack s, String id) {
        return JjkRegistries.domain(s.getServer(), id);
    }

    private static int info(CommandContext<CommandSourceStack> c) {
        String s = DomainManager.describe();
        c.getSource().sendSuccess(() -> Component.literal(s), false);
        return 1;
    }

    private static int cast(CommandContext<CommandSourceStack> c, String id) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Optional<DomainDef> def = id == null ? DomainManager.domainOf(p) : def(c.getSource(), id);
        if (def.isEmpty()) {
            c.getSource().sendFailure(Component.translatable("jjkcraft.cmd.domain.none"));
            return 0;
        }
        SorcererData d = p.getData(ModAttachments.SORCERER);
        DomainManager.cast(p, def.get(), d.gradeIndex, d.domainMastery, 0f);
        return 1;
    }

    private static int dummy(CommandContext<CommandSourceStack> c, float yaw) throws CommandSyntaxException {
        Optional<DomainDef> def = def(c.getSource(), StringArgumentType.getString(c, "domain"));
        if (def.isEmpty()) {
            c.getSource().sendFailure(Component.translatable("jjkcraft.cmd.domain.none"));
            return 0;
        }
        ServerLevel level = c.getSource().getLevel();
        Vec3 pos = Vec3Argument.getVec3(c, "pos");
        TrainingDummy dm = ModRegistries.TRAINING_DUMMY.get().create(level);
        if (dm == null) return 0;
        dm.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        dm.setYHeadRot(yaw);
        dm.setYBodyRot(yaw);
        level.addFreshEntity(dm);
        int grade = IntegerArgumentType.getInteger(c, "grade");
        DomainManager.cast(dm, def.get(), grade, 0, 0f);
        return 1;
    }

    private static DomainInstance mine(CommandContext<CommandSourceStack> c) {
        Entity e = c.getSource().getEntity();
        if (e == null) return null;
        DomainInstance i = DomainManager.ownedBy(e);
        if (i == null) i = DomainManager.memberOf(e);
        if (i == null) {
            // the nearest domain to the executor (a barrier hit from outside)
            double best = Double.MAX_VALUE;
            for (DomainInstance x : DomainManager.all()) {
                if (DomainManager.levelOf(x) != e.level()) continue;
                double dist = x.centerInWorld().distanceTo(e.position());
                if (dist < best) {
                    best = dist;
                    i = x;
                }
            }
        }
        return i;
    }

    private static int end(CommandContext<CommandSourceStack> c) {
        DomainInstance i = mine(c);
        if (i == null) return 0;
        DomainManager.end(i, DomainInstance.End.COMMAND);
        return 1;
    }

    private static int time(CommandContext<CommandSourceStack> c, int ticks) {
        DomainInstance i = mine(c);
        if (i == null) return 0;
        i.setRemaining(ticks);
        return 1;
    }

    private static int barrier(CommandContext<CommandSourceStack> c, String side, float amount) {
        DomainInstance i = mine(c);
        if (i == null) return 0;
        var b = "inner".equals(side) ? i.innerBarrier() : i.outerBarrier();
        if (b == null) return 0;
        DomainManager.hitBarrier(b, amount, c.getSource().getEntity(), b.level().getGameTime());
        return 1;
    }
}
