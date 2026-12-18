package com.tylermessick.jjkcraft.domain.content;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHits;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.tenshadows.ShadowTravel;
import com.tylermessick.jjkcraft.move.tenshadows.TenShadowsMoves;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Domain content wiring (M3): registers the Unlimited Void and Chimera Shadow Garden sure-hits and sets the hooks they
 * need in shared code (cast pipeline, Ten Shadows). Also the Unlimited Void rules: a player in information overload
 * cannot act (no attacks, no item use, no technique), and with owner_immune_from_frozen the owner takes no damage from
 * anyone it holds.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class DomainContent {
    private DomainContent() {}

    public static final String OWNER_IMMUNE = "owner_immune_from_frozen";

    /** Called from SureHits.init() in the mod constructor. */
    public static void init() {
        SureHits.register(FreezeInfo.NAME, new FreezeInfo());
        SureHits.register(FreeSummons.NAME, new FreeSummons());
        CastPipeline.FREE = CastPipeline.FREE.or(FreeSummons::free);
        CastPipeline.STUNNED = CastPipeline.STUNNED.or(FreezeInfo::frozen);
        TenShadowsMoves.SUMMON_COPIES = FreeSummons::copies;
        ShadowTravel.SHADOW_FLOOR = ShadowTravel.SHADOW_FLOOR.or(FreeSummons::shadowFloor);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncoming(LivingIncomingDamageEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide || FreezeInfo.ACTIVE.isEmpty()) return;
        Entity by = e.getSource().getEntity();
        if (by == null || by == victim) return;
        for (DomainView d : FreezeInfo.ACTIVE.keySet()) {
            if (d.owner() == victim && d.def().rules().contains(OWNER_IMMUNE) && FreezeInfo.frozenBy(by, victim)) {
                e.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    static void onAttack(AttackEntityEvent e) {
        if (!e.getEntity().level().isClientSide && FreezeInfo.frozen(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onUse(PlayerInteractEvent.RightClickItem e) {
        Player p = e.getEntity();
        if (!p.level().isClientSide && FreezeInfo.frozen(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        FreezeInfo.clearAll();
        FreeSummons.clearAll();
    }
}
