package com.tylermessick.jjkcraft.move.csm;

import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.move.techb.TechB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Cursed Spirit Manipulation: a collector. Absorb (weakened curses into the roster), Release (a stored curse fights for
 * you), Roster swap, Prism Serpent (ride and ram), Maximum: Uzumaki (the whole roster as one spiral blast). No domain.
 */
public final class CsmMoves {
    private CsmMoves() {}

    public static void init(IEventBus modBus) {
        TechB.init(modBus);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, Csm::onServerTick);
        NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, Csm::onChangeTarget);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Csm::onDamage);
        NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, Csm::onDeath);
        NeoForge.EVENT_BUS.addListener(LivingDropsEvent.class, Csm::onDrops);
        NeoForge.EVENT_BUS.addListener(LivingExperienceDropEvent.class, Csm::onXp);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, Csm::onJoin);
    }

    public static void register() {
        Executors.register("absorb_curse", AbsorbExec::new);
        Executors.register("release_summon", ReleaseExec::new);
        Executors.register("roster_cycle", RosterCycle::new);
        Executors.register("mount_ram", MountRam::new);
        Executors.register("spiral_blast", Uzumaki::new);
    }
}
