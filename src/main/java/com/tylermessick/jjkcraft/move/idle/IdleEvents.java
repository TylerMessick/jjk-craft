package com.tylermessick.jjkcraft.move.idle;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.BlackFlash;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Set;

/**
 * Idle Transfiguration's rules outside its executors:
 * <ul>
 *   <li>The passive: a player with the technique takes half damage from anything that does not hit the soul. Soul hits
 *   are the technique_soul damage type (Soul Touch, isomers, Resonance), Black Flash, Shrine's moves and another Idle
 *   Transfiguration user's hits.</li>
 *   <li>Instant Spirit Body: the transformed caster's melee lands on the soul (converted to a soul technique hit).</li>
 *   <li>Body Repel spike shell: a melee attacker takes the thorns; wing glide slows the fall and drifts forward.</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class IdleEvents {
    private IdleEvents() {}

    static final Set<String> SOUL_TECHNIQUES = Set.of("shrine", IdleMoves.TECHNIQUE);

    public static boolean hasTechnique(Entity e) {
        if (!(e instanceof Player p)) return false;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        return d.technique != null && d.technique.getPath().equals(IdleMoves.TECHNIQUE);
    }

    /** True if {@code src} hits the soul (the passive does not halve it). */
    public static boolean hitsSoul(DamageSource src) {
        if (src.is(Hit.TECHNIQUE_SOUL) || src.is(BlackFlash.DAMAGE)) return true;
        if (src instanceof Hit.TechniqueDamageSource t && t.move != null && SOUL_TECHNIQUES.contains(t.move.technique())) return true;
        Entity by = src.getEntity();
        return by != null && hasTechnique(by);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onIncoming(LivingIncomingDamageEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide) return;
        DamageSource src = e.getSource();
        Entity by = src.getEntity();
        // Spirit Body: a plain melee hit from the transformed caster becomes a soul hit
        if (by instanceof LivingEntity att && by == src.getDirectEntity() && SpiritBody.active(att) && Hit.tags(src).isEmpty() && by != victim) {
            MoveDef mv = SpiritBody.ACTIVE.get(att.getUUID());
            float amount = e.getAmount();
            e.setCanceled(true);
            Hit.strike(att, mv, victim, amount, List.of(Hit.SOUL, Hit.MELEE, Hit.RAW));
            return;
        }
        // spike shell: the attacker's hand finds the spikes
        if (BodyRepel.form(victim) == BodyRepel.SPIKE_SHELL && by instanceof LivingEntity att && by == src.getDirectEntity()
                && att != victim && att.distanceToSqr(victim) < 25 && !Hit.tags(src).contains("thorns")) {
            float[] st = BodyRepel.STATS.get(victim.getUUID());
            Hit.strike(victim, null, att, st != null ? st[0] : 4f, List.of(Hit.RAW, "thorns"));
        }
        if (hasTechnique(victim) && !hitsSoul(src) && !src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            e.setAmount(e.getAmount() * 0.5f);
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post e) {
        // the glide itself is the client's (it moves its own player): IdleClient clamps the fall where the it_form
        // wings follow the local player; the server only forgives the fall
        Player p = e.getEntity();
        if (!p.level().isClientSide && BodyRepel.form(p) == BodyRepel.WING_GLIDE && !p.onGround()) p.fallDistance = 0;
    }
}
