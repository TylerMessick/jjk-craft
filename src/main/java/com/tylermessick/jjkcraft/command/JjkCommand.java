package com.tylermessick.jjkcraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.tylermessick.jjkcraft.core.Awakening;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Stats;
import com.tylermessick.jjkcraft.core.TechniqueHolders;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.Technique;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * /jjk: info, awaken, reset, technique (admin assignment), and debug setters used by the smoke scene.
 * Everything but info needs permission level 2.
 */
public final class JjkCommand {
    private JjkCommand() {}

    private static final SuggestionProvider<CommandSourceStack> TECHNIQUES = (ctx, b) ->
            SharedSuggestionProvider.suggestResource(
                    ctx.getSource().registryAccess().registryOrThrow(JjkRegistries.TECHNIQUE).keySet(), b);

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("jjk")
                .then(Commands.literal("info")
                        .executes(c -> info(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> info(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("awaken").requires(s -> s.hasPermission(2))
                        .executes(c -> awaken(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> awaken(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                        .executes(c -> reset(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> reset(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("technique").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("technique", ResourceLocationArgument.id()).suggests(TECHNIQUES)
                                .executes(c -> technique(c, c.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(c -> technique(c, EntityArgument.getPlayer(c, "player"))))))
                .then(DomainCommand.node())
                .then(NeCommand.node())
                .then(Commands.literal("debug").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("grade").then(Commands.argument("index", IntegerArgumentType.integer(0, 5))
                                .executes(c -> grade(c, IntegerArgumentType.getInteger(c, "index")))))
                        .then(Commands.literal("ce").then(Commands.argument("percent", FloatArgumentType.floatArg(0, 100))
                                .executes(c -> cePercent(c, FloatArgumentType.getFloat(c, "percent")))))
                        .then(Commands.literal("combat").executes(JjkCommand::combat))
                        .then(Commands.literal("cooldowns").executes(JjkCommand::clearCooldowns))
                        .then(Commands.literal("burnout").then(Commands.argument("ticks", IntegerArgumentType.integer(0, 72000))
                                .executes(c -> burnout(c, IntegerArgumentType.getInteger(c, "ticks")))))
                        .then(Commands.literal("domainfx").then(Commands.argument("domain", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .executes(c -> domainFx(c, com.mojang.brigadier.arguments.StringArgumentType.getString(c, "domain")))))
                        .then(Commands.literal("origin").then(Commands.argument("origin", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(Origin.values()).map(Origin::key), b))
                                .executes(c -> origin(c, com.mojang.brigadier.arguments.StringArgumentType.getString(c, "origin")))))));
    }

    /**
     * Sends this player a fake ACTIVE S2C_DomainState for a domain id centered on them (or NONE for "off"), so domain
     * visuals can be checked without a real domain. Server state is untouched.
     */
    private static int domainFx(CommandContext<CommandSourceStack> c, String id) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (id.equals("off")) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, com.tylermessick.jjkcraft.net.S2CDomainState.none());
            return 1;
        }
        String interior = com.tylermessick.jjkcraft.data.JjkRegistries.domain(p.server, id).map(d -> d.interior()).orElse("");
        long now = p.level().getGameTime();
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new com.tylermessick.jjkcraft.net.S2CDomainState(
                com.tylermessick.jjkcraft.net.S2CDomainState.ACTIVE, id, interior, p.getId(), p.getX(), p.getY(), p.getZ(),
                20f, now, now + 400));
        return 1;
    }

    private static SorcererData data(ServerPlayer p) {
        return p.getData(ModAttachments.SORCERER);
    }

    private static Component techniqueName(SorcererData d) {
        return d.technique == null ? Component.translatable("jjkcraft.none")
                : Component.translatable("technique.jjkcraft." + d.technique.getPath());
    }

    private static int info(CommandContext<CommandSourceStack> c, ServerPlayer p) {
        SorcererData d = data(p);
        c.getSource().sendSuccess(() -> Component.translatable("jjkcraft.cmd.info", p.getDisplayName(),
                Component.translatable("origin.jjkcraft." + d.origin.key()), techniqueName(d),
                Component.translatable("grade.jjkcraft." + d.gradeIndex),
                String.format("%.0f", d.ce), String.format("%.0f", CeSystem.maxCe(d))), false);
        return 1;
    }

    private static int awaken(CommandContext<CommandSourceStack> c, ServerPlayer p) {
        if (!Awakening.awaken(p)) {
            c.getSource().sendFailure(Component.translatable("jjkcraft.cmd.already_awakened", p.getDisplayName()));
            return 0;
        }
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> c, ServerPlayer p) {
        TechniqueHolders.get(p.server).release(p.getUUID());
        data(p).reset();
        com.tylermessick.jjkcraft.move.CastPipeline.onTechniqueChanged(p);
        Stats.apply(p);
        CeSystem.sync(p, true);
        c.getSource().sendSuccess(() -> Component.translatable("jjkcraft.cmd.reset", p.getDisplayName()), true);
        return 1;
    }

    private static int technique(CommandContext<CommandSourceStack> c, ServerPlayer p) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "technique");
        Technique t = JjkRegistries.technique(c.getSource().registryAccess(), id).orElse(null);
        if (t == null) {
            c.getSource().sendFailure(Component.translatable("jjkcraft.cmd.unknown_technique", id.toString()));
            return 0;
        }
        SorcererData d = data(p);
        if (d.origin == Origin.NON_SORCERER || d.origin == Origin.HEAVENLY_RESTRICTION) {
            d.origin = Awakening.SHRINE.equals(t.id()) ? Origin.VESSEL : Origin.SORCERER;
            d.ce = GameData.grade(d.gradeIndex).maxCe();
        }
        Awakening.setTechnique(p, d, id);
        Stats.apply(p);
        CeSystem.sync(p, true);
        c.getSource().sendSuccess(() -> Component.translatable("jjkcraft.cmd.technique", p.getDisplayName(), techniqueName(d)), true);
        return 1;
    }

    private static int grade(CommandContext<CommandSourceStack> c, int index) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SorcererData d = data(p);
        d.gradeIndex = index;
        Stats.apply(p);
        CeSystem.sync(p, true);
        c.getSource().sendSuccess(() -> Component.translatable("jjkcraft.cmd.grade", Component.translatable("grade.jjkcraft." + index)), false);
        return 1;
    }

    private static int cePercent(CommandContext<CommandSourceStack> c, float pct) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SorcererData d = data(p);
        d.ce = CeSystem.maxCe(d) * pct / 100f;
        CeSystem.sync(p, true);
        return 1;
    }

    private static int combat(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        CeSystem.markCombat(p, p.level().getGameTime());
        CeSystem.sync(p, true);
        return 1;
    }

    private static int clearCooldowns(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        data(p).cooldowns.clear();
        CeSystem.sync(p, true);
        return 1;
    }

    private static int burnout(CommandContext<CommandSourceStack> c, int ticks) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        data(p).burnoutUntil = p.level().getGameTime() + ticks;
        CeSystem.sync(p, true);
        return 1;
    }

    private static int origin(CommandContext<CommandSourceStack> c, String name) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SorcererData d = data(p);
        d.origin = Origin.byName(name);
        if (!d.origin.hasCe()) d.ce = 0;
        Stats.apply(p);
        CeSystem.sync(p, true);
        return 1;
    }
}
