package com.tylermessick.jjkcraft.combat;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Tracked;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Game-bus wiring for the M1 combat core. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class CombatEvents {
    private CombatEvents() {}

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post e) {
        if (e.getLevel() instanceof ServerLevel sl) {
            CinematicLock.tick(sl);
            Freeze.tick(sl);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onPlayerTick(PlayerTickEvent.Pre e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        SorcererData d = sp.getData(ModAttachments.SORCERER);
        Reinforcement.tick(sp, d);
        // resend the visible state whenever it changed for any reason (Zone ending, /jjk reset, technique change)
        var ts = Tracked.state(sp);
        int key = ts.flags() * 31 + Float.floatToIntBits(ts.auraScale());
        if (key != d.sentTracked) {
            d.sentTracked = key;
            Tracked.mark(sp);
        }
    }

    /** True for a melee hit dealt directly by {@code src}'s attacker (vanilla or Epic Fight), never our own Black Flash. */
    static boolean isMelee(DamageSource src) {
        return src.getEntity() instanceof ServerPlayer && src.getDirectEntity() == src.getEntity()
                && !src.is(DamageTypeTags.IS_PROJECTILE) && !src.is(DamageTypeTags.IS_EXPLOSION) && !src.is(BlackFlash.DAMAGE);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncoming(LivingIncomingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide) return;
        long now = target.level().getGameTime();
        // the Cinematic Lock: frozen participants take only the cinematic's own queued damage
        if (Freeze.isLocked(target) && !CinematicLock.applying) {
            e.setCanceled(true);
            return;
        }
        DamageSource src = e.getSource();
        if (src.getEntity() instanceof ServerPlayer attacker) {
            if (Freeze.isLocked(attacker) && !CinematicLock.applying) {
                e.setCanceled(true);
                return;
            }
            if (isMelee(src)) {
                if (BlackFlash.suppressed(attacker, now)) { // the Black Flash replaced this follow-up hit
                    e.setCanceled(true);
                    return;
                }
                BlackFlash.onContact(attacker, target, e.getAmount(), now);
            }
        }
    }

    @SubscribeEvent
    static void onAttack(AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp && Freeze.isLocked(sp)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer about) Tracked.sendTo(viewer, about);
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            Reinforcement.set(sp, false);
            BlackFlash.forget(sp);
            CinematicLock.forget(sp);
            Freeze.release(sp);
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            sp.getData(ModAttachments.SORCERER).reinforcing = false;
            BlackFlash.forget(sp);
            Tracked.mark(sp);
        }
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        CinematicLock.clear();
        Freeze.clear();
    }
}
