package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sure-hit counters, checked per occupant per sure-hit tick, in this order (Build spec section 5): Heavenly
 * Restriction origin, amplificationOn, simpleDomainOn or holding Hollow Wicker Basket (M5 item), party member of the
 * owner (same scoreboard team in v1). Any match = no sure-hit. The domain core calls this; the counters agent owns it.
 *
 * <p>Domain Amplification also nullifies every technique effect that touches its user: {@link #nullifies} is the
 * question the effect code asks (the Hit blocker registered here for technique hits and sure-hit, Fx's pull, knock,
 * root and effect helpers, Blue's field), {@link #nullified} shows the nullification on the body.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class Counters {
    private Counters() {}

    /** True if the sure-hit of {@code owner}'s domain must not land on {@code occupant}. */
    public static boolean blocksSureHit(LivingEntity occupant, @Nullable Entity owner) {
        if (occupant == owner) return true;
        if (occupant instanceof Player p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            if (d.origin == Origin.HEAVENLY_RESTRICTION) return true;
            if (d.amplificationOn) return true;
            if (d.simpleDomainOn) return true;
            if (holdsWickerBasket(p)) return true;
        }
        return owner != null && occupant.isAlliedTo(owner);
    }

    /** Hollow Wicker Basket (M5 cursed tool): held in either hand it works as Simple Domain against sure-hit. */
    static boolean holdsWickerBasket(Player p) {
        return (isBasket(p.getMainHandItem().getItem()) || isBasket(p.getOffhandItem().getItem())) && BASKET_OK.test(p);
    }

    /** M5: the basket works only while its holder can pay its upkeep (cursed tools, HollowWickerBasket). */
    public static java.util.function.Predicate<Player> BASKET_OK = p -> true;

    private static boolean isBasket(net.minecraft.world.item.Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        return id.getNamespace().equals(JjkCraft.MOD_ID) && id.getPath().equals("hollow_wicker_basket");
    }

    /** True while technique effects on {@code e} are nullified (Domain Amplification on). */
    public static boolean nullifies(@Nullable Entity e) {
        return e instanceof Player p && p.getData(ModAttachments.SORCERER).amplificationOn;
    }

    /** The Hit blocker: a technique hit (or a sure-hit) on an amplified body is nullified; sure-hit on a countered body does not land. */
    static boolean blocks(Hit.Info h) {
        LivingEntity t = h.target();
        if (h.attacker() == t) return false;
        if (h.has(Hit.SURE_HIT) && blocksSureHit(t, h.attacker())) {
            if (nullifies(t)) nullified(t, h.attacker() != null ? h.attacker().position() : null);
            return true;
        }
        if (h.has(Hit.BLACK_FLASH) || h.has("positive_energy")) return false;
        if (nullifies(t) && (h.move() != null || h.has(Hit.SURE_HIT))) {
            nullified(t, h.attacker() != null ? h.attacker().getEyePosition() : null);
            return true;
        }
        return false;
    }

    private static final Map<UUID, Long> LAST_FX = new HashMap<>();

    /** Shows a nullification on an amplified body: the film ripples where the effect touched it. At most every 4 ticks. */
    public static void nullified(LivingEntity body, @Nullable Vec3 from) {
        if (!(body.level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();
        Long last = LAST_FX.get(body.getUUID());
        if (last != null && now - last < 4 && now >= last) return;
        LAST_FX.put(body.getUUID(), now);
        if (LAST_FX.size() > 256) LAST_FX.clear();
        Vec3 dir = from == null ? body.getLookAngle() : from.subtract(body.position().add(0, body.getBbHeight() * 0.55, 0));
        double hy = from == null ? 0.6 : Math.max(0.1, Math.min(0.95, (from.y - body.getY()) / body.getBbHeight()));
        SpellFx fx = SpellFx.create(sl, "amp_null", "", body.position());
        fx.setLife(16).setFollow(body).setOwner(body).setStyle((int) Math.round(hy * 100));
        fx.setDir(new Vec3(dir.x, 0, dir.z).lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : new Vec3(dir.x, 0, dir.z));
        sl.addFreshEntity(fx);
        if (body instanceof ServerPlayer p)
            CounterSystem.move(p, CounterSystem.AMPLIFICATION).ifPresent(m -> Moves.play(p, m.sounds().impact(), 0.9f, 0.9f + 0.2f * p.getRandom().nextFloat()));
    }

    @SubscribeEvent
    static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(() -> Hit.addBlocker(Counters::blocks));
    }
}
