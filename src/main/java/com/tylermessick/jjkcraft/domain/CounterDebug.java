package com.tylermessick.jjkcraft.domain;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.limitless.InfinitySystem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Comparator;
import java.util.List;

/**
 * /jjk debug counter ... (op): staging helpers for the counters' smoke scene and manual checks. Registered on its own
 * and merged into the /jjk tree by Brigadier, so JjkCommand stays untouched.
 * <ul>
 * <li>fatigue &lt;0-60&gt;: set RCT Fatigue.</li>
 * <li>health &lt;hp&gt;: set your health.</li>
 * <li>infinity_dummy: switch Infinity on for the nearest training dummy (8 blocks).</li>
 * <li>strike &lt;move&gt; &lt;damage&gt;: the nearest training dummy hits you with that technique move (a projectile hit).</li>
 * <li>ally: a tamed wolf (yours) at half health 2 blocks in front of you, for output RCT.</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class CounterDebug {
    private CounterDebug() {}

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("jjk").then(Commands.literal("debug").requires(s -> s.hasPermission(2))
                .then(Commands.literal("counter")
                        .then(Commands.literal("fatigue").then(Commands.argument("value", IntegerArgumentType.integer(0, 60))
                                .executes(c -> fatigue(c, IntegerArgumentType.getInteger(c, "value")))))
                        .then(Commands.literal("health").then(Commands.argument("hp", FloatArgumentType.floatArg(1, 1024))
                                .executes(c -> health(c, FloatArgumentType.getFloat(c, "hp")))))
                        .then(Commands.literal("infinity_dummy").executes(CounterDebug::infinityDummy))
                        .then(Commands.literal("strike").then(Commands.argument("move", StringArgumentType.word())
                                .then(Commands.argument("damage", FloatArgumentType.floatArg(0, 100))
                                        .executes(c -> strike(c, StringArgumentType.getString(c, "move"), FloatArgumentType.getFloat(c, "damage"))))))
                        .then(Commands.literal("ally").executes(CounterDebug::ally)))));
    }

    private static int fatigue(CommandContext<CommandSourceStack> c, int v) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.rctFatigue = v;
        if (v < 60) d.rctLockUntil = 0;
        CounterSystem.touchRct(p);
        CeSystem.sync(p, true);
        c.getSource().sendSuccess(() -> Component.literal("RCT fatigue " + v), false);
        return 1;
    }

    private static int health(CommandContext<CommandSourceStack> c, float hp) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        p.setHealth(Math.min(hp, p.getMaxHealth()));
        return 1;
    }

    private static TrainingDummy dummy(ServerPlayer p) {
        List<TrainingDummy> l = p.level().getEntitiesOfClass(TrainingDummy.class, p.getBoundingBox().inflate(8));
        return l.stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(p))).orElse(null);
    }

    private static int infinityDummy(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        TrainingDummy d = dummy(p);
        if (d == null) {
            c.getSource().sendFailure(Component.literal("no training dummy within 8 blocks"));
            return 0;
        }
        InfinitySystem.enable(d, 1f, 0.55f, 0.3f, 3f, 100, List.of("amplification", "sure_hit", "inverted_spear", "black_flash", "soul"));
        c.getSource().sendSuccess(() -> Component.literal("Infinity on the training dummy"), false);
        return 1;
    }

    private static int strike(CommandContext<CommandSourceStack> c, String move, float dmg) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        LivingEntity from = dummy(p);
        float dealt = Hit.strike(from, Moves.get(p.registryAccess(), move).orElse(null), p, dmg, List.of(Hit.PROJECTILE, Hit.RAW));
        c.getSource().sendSuccess(() -> Component.literal("strike " + move + " dealt " + dealt), false);
        return 1;
    }

    private static int ally(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Wolf w = EntityType.WOLF.create(p.level());
        if (w == null) return 0;
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 at = p.position().add(look.scale(2.2));
        w.moveTo(at.x, p.getY(), at.z, p.getYRot() + 180, 0);
        w.tame(p);
        w.setOrderedToSit(true);
        w.setInSittingPose(true);
        p.level().addFreshEntity(w);
        w.setHealth(w.getMaxHealth() * 0.4f);
        c.getSource().sendSuccess(() -> Component.literal("ally wolf at " + Math.round(w.getHealth()) + " HP"), false);
        return 1;
    }
}
