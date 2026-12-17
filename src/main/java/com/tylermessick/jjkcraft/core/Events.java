package com.tylermessick.jjkcraft.core;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.command.JjkCommand;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Game-bus wiring for M0: data reload, commands, CE tick, combat tag, Awakening trigger, sync on join/respawn. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Events {
    private Events() {}

    /** Entities whose kill by a non-sorcerer triggers Awakening (Grade 4 curses from M4; vanilla hostiles until then). */
    public static final TagKey<EntityType<?>> AWAKENING_TRIGGERS = TagKey.create(Registries.ENTITY_TYPE, JjkCraft.id("awakening_triggers"));

    @SubscribeEvent
    static void onReload(AddReloadListenerEvent e) {
        e.addListener(new GameData.Loader());
    }

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent e) {
        JjkCommand.register(e.getDispatcher());
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer sp) CeSystem.serverTick(sp);
    }

    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide) return;
        long now = target.level().getGameTime();
        if (target instanceof Player p) CeSystem.markCombat(p, now);
        if (e.getSource().getEntity() instanceof Player p) CeSystem.markCombat(p, now);
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer killer)) return;
        if (killer.getData(ModAttachments.SORCERER).awakened()) return;
        if (e.getEntity().getType().is(AWAKENING_TRIGGERS)) Awakening.awaken(killer);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) refresh(sp);
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) refresh(sp);
    }

    @SubscribeEvent
    static void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) refresh(sp);
    }

    private static void refresh(ServerPlayer sp) {
        Stats.apply(sp);
        CeSystem.sync(sp, true);
    }
}
