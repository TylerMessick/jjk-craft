package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Who is under the floor right now (Shadow Travel), and what that means for everyone else: mobs cannot pick them as a
 * target (a Warden still can: it hunts by vibration), nothing hits them from an entity, and they cannot hit anything.
 * Also the shadow inventory: a 9-slot store kept with the player.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class ShadowTravel {
    private ShadowTravel() {}

    private static final Set<UUID> SUBMERGED = new HashSet<>();

    public static boolean submerged(Entity e) {
        return e != null && SUBMERGED.contains(e.getUUID());
    }

    static void set(Player p, boolean on) {
        if (on) SUBMERGED.add(p.getUUID());
        else SUBMERGED.remove(p.getUUID());
    }

    /** Ground that is all shadow whatever the light (Chimera Shadow Garden's floor); set by the domain content. */
    public static java.util.function.BiPredicate<Level, BlockPos> SHADOW_FLOOR = (l, b) -> false;

    /** Light that forces you out of the shadow: block or sky light at the feet of {@code max_light + 1} or more. */
    static boolean tooBright(Level level, BlockPos feet, int maxLight) {
        if (SHADOW_FLOOR.test(level, feet)) return false;
        return level.getMaxLocalRawBrightness(feet) > maxLight;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onTarget(LivingChangeTargetEvent e) {
        LivingEntity t = e.getNewAboutToBeSetTarget();
        if (t != null && submerged(t) && !(e.getEntity() instanceof Warden)) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onDamage(LivingIncomingDamageEvent e) {
        Entity by = e.getSource().getEntity();
        if (by != null && submerged(by) && by != e.getEntity()) {
            e.setCanceled(true);
            return;
        }
        if (submerged(e.getEntity()) && by != null && !(by instanceof Warden)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onAttack(AttackEntityEvent e) {
        if (submerged(e.getEntity())) e.setCanceled(true);
    }

    // ---------------------------------------------------------------- shadow inventory

    /** Opens the player's shadow store; edits write straight back into their saved data. */
    static void openInventory(ServerPlayer p, int slots) {
        ShadowData d = TenShadowsMoves.data(p);
        d.ensureSize(slots);
        SimpleContainer box = new SimpleContainer(slots) {
            @Override
            public void setChanged() {
                super.setChanged();
                save(this, d);
            }

            @Override
            public void stopOpen(Player pl) {
                super.stopOpen(pl);
                save(this, d);
            }
        };
        for (int i = 0; i < slots; i++) box.setItem(i, d.inventory.get(i).copy());
        int rows = Math.max(1, Math.min(6, (slots + 8) / 9));
        MenuType<ChestMenu> type = switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ChestMenu(type, id, inv, box, rows),
                Component.translatable("container.jjkcraft.shadow_inventory")));
    }

    static void save(SimpleContainer box, ShadowData d) {
        NonNullList<ItemStack> l = NonNullList.withSize(box.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < l.size(); i++) l.set(i, box.getItem(i).copy());
        d.inventory = l;
    }
}
