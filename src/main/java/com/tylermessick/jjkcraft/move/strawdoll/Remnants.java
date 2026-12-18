package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.item.strawdoll.RemnantLink;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Remnants: whenever a Straw Doll user lands a hit (nails, hammer, fists, anything), a scrap of the target tears away
 * and flies to them as a Remnant linked to the target's UUID, one per target held at a time. Resonance spends one.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Remnants {
    private Remnants() {}

    public static boolean isStrawDoll(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        return d.technique != null && d.technique.equals(JjkCraft.id(StrawDollMoves.TECHNIQUE));
    }

    public static ItemStack make(Entity target) {
        ItemStack s = new ItemStack(StrawDollMoves.REMNANT.get());
        s.set(StrawDollMoves.REMNANT_LINK.get(), new RemnantLink(target.getUUID(), target.getName().getString()));
        return s;
    }

    @Nullable
    public static RemnantLink link(ItemStack s) {
        return s.isEmpty() ? null : s.get(StrawDollMoves.REMNANT_LINK.get());
    }

    /** The inventory slot of a Remnant linked to {@code target}, or -1. */
    public static int slotOf(ServerPlayer p, UUID target) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            RemnantLink l = link(inv.getItem(i));
            if (l != null && l.target().equals(target)) return i;
        }
        return -1;
    }

    /**
     * The entity a Resonance cast now would curse: the Remnant in the main hand or off hand first, then the nearest
     * reachable owner of any Remnant carried. Null if none is alive in this level within {@code range}.
     */
    @Nullable
    public static LivingEntity reachable(ServerPlayer p, double range) {
        ServerLevel level = p.serverLevel();
        for (ItemStack s : new ItemStack[]{p.getMainHandItem(), p.getOffhandItem()}) {
            LivingEntity e = resolve(level, p, link(s), range);
            if (e != null) return e;
        }
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            LivingEntity e = resolve(level, p, link(inv.getItem(i)), range);
            if (e != null && e.distanceToSqr(p) < bd) {
                bd = e.distanceToSqr(p);
                best = e;
            }
        }
        return best;
    }

    public static boolean carriesAny(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (link(inv.getItem(i)) != null) return true;
        return false;
    }

    @Nullable
    private static LivingEntity resolve(ServerLevel level, ServerPlayer p, @Nullable RemnantLink l, double range) {
        if (l == null) return null;
        Entity e = level.getEntity(l.target());
        if (!(e instanceof LivingEntity le) || !le.isAlive() || le == p) return null;
        return le.distanceToSqr(p) <= range * range ? le : null;
    }

    /** Uses up one Remnant linked to {@code target}. */
    public static void consume(ServerPlayer p, UUID target) {
        int slot = slotOf(p, target);
        if (slot >= 0) p.getInventory().getItem(slot).shrink(1);
    }

    // ---------------------------------------------------------------- tearing a Remnant off

    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide || e.getNewDamage() <= 0) return;
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || p == target || !isStrawDoll(p)) return;
        if (e.getSource() instanceof Hit.TechniqueDamageSource t && t.move != null && "remote_curse".equals(t.move.executor())) return;
        Params rp = Moves.get(p.registryAccess(), "resonance").map(Params::new).orElse(null);
        if (rp != null && !rp.b("remnant_from_hits", true)) return;
        if (slotOf(p, target.getUUID()) >= 0) return;
        ItemStack s = make(target);
        if (!p.getInventory().add(s)) p.drop(s, false);
        Vec3 from = target.position().add(0, target.getBbHeight() * 0.6, 0);
        SpellFx fx = SpellFx.create((ServerLevel) target.level(), SdFx.REMNANT, StrawDollMoves.TECHNIQUE, from);
        fx.setOwner(p);
        fx.setLife(rp == null ? 10 : rp.i("remnant_fly_t", 10));
        fx.setDir(p.position().subtract(from));
        target.level().addFreshEntity(fx);
        Moves.play(target.level(), from, "minecraft:entity.item.pickup", 0.35f, 0.7f);
    }
}
