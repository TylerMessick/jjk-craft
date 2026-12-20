package com.tylermessick.jjkcraft.move.shrine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.domain.SureHits;
import com.tylermessick.jjkcraft.hub.CursedFingerItem;
import com.tylermessick.jjkcraft.hub.HubReg;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Executors;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Shrine (Vessel only): everything server/common. init() runs in the mod constructor, register() in common setup.
 * <ul>
 * <li>invisible_slash: Dismantle (Z, 1 finger), {@link Dismantle}</li>
 * <li>shrine_touch_strike: Cleave (X, 3), {@link Cleave} (its own name: Idle Transfiguration owns touch_strike)</li>
 * <li>grid_slash: Dismantle Web (C, 6), {@link DismantleWeb}</li>
 * <li>flame_arrow: Fuga (V, 15), {@link Fuga}</li>
 * <li>world_cut: World-Cutting Slash (B, 20), {@link WorldCut}</li>
 * <li>shrine_slashes: Malevolent Shrine's sure-hit (10), {@link ShrineDomain}</li>
 * <li>fingers ({@link Fingers}) and Takeover ({@link Takeover})</li>
 * </ul>
 * Debug command (op): /shrine fingers &lt;0..20&gt;, /shrine eat &lt;0..19&gt;, /shrine takeover [ticks], /shrine takeover end.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class ShrineMoves {
    private ShrineMoves() {}

    private static boolean hooked;

    public static void init(IEventBus modBus) {
    }

    public static void register() {
        Executors.register("invisible_slash", Dismantle::new);
        Executors.register("shrine_touch_strike", Cleave::new);
        Executors.register("grid_slash", DismantleWeb::new);
        Executors.register("flame_arrow", Fuga::new);
        Executors.register("world_cut", WorldCut::new);
        SureHits.register(ShrineDomain.NAME, new ShrineDomain());
        if (!hooked) {
            hooked = true;
            CursedFingerItem.ON_VESSEL_EAT = CursedFingerItem.ON_VESSEL_EAT.andThen(Fingers::onVesselEat);
            DomainManager.UNLOCK = chain(DomainManager.UNLOCK);
            CastPipeline.STUNNED = CastPipeline.STUNNED.or(Takeover::stunned);
        }
    }

    private static java.util.function.BiFunction<ServerPlayer, com.tylermessick.jjkcraft.data.DomainDef, Boolean> chain(
            java.util.function.BiFunction<ServerPlayer, com.tylermessick.jjkcraft.data.DomainDef, Boolean> prev) {
        return (p, def) -> {
            Boolean mine = Fingers.domainUnlock(p, def);
            return mine != null ? mine : prev.apply(p, def);
        };
    }

    /** Sets a Vessel's finger count directly (fingers 1..n marked eaten, meter 5 per finger). */
    public static void setFingers(ServerPlayer p, int n) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.fingers = n;
        d.fingerMask = n >= 32 ? -1 : (1 << n) - 1;
        d.takeover = Math.min(100, n * Fingers.TAKEOVER_PER_FINGER);
        try {
            p.getData(HubReg.HUB).fingerBits = d.fingerMask;
        } catch (Throwable ignored) {
        }
        CeSystem.sync(p, true);
    }

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("shrine").requires(s -> s.hasPermission(2))
                .then(Commands.literal("fingers").then(Commands.argument("n", IntegerArgumentType.integer(0, 20)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    int n = IntegerArgumentType.getInteger(c, "n");
                    setFingers(p, n);
                    c.getSource().sendSuccess(() -> Component.literal("fingers " + n), false);
                    return n;
                })))
                .then(Commands.literal("eat").then(Commands.argument("index", IntegerArgumentType.integer(0, 19)).executes(c -> {
                    CursedFingerItem.eat(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "index"));
                    return 1;
                })))
                .then(Commands.literal("takeover")
                        .executes(c -> {
                            Takeover.start(c.getSource().getPlayerOrException(), Takeover.DURATION_T);
                            return 1;
                        })
                        .then(Commands.literal("end").executes(c -> {
                            Takeover.end(c.getSource().getPlayerOrException(), false);
                            return 1;
                        }))
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 2400)).executes(c -> {
                            Takeover.start(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "ticks"));
                            return 1;
                        }))));
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        Takeover.clearAll();
        ShrineDomain.clearAll();
    }
}
