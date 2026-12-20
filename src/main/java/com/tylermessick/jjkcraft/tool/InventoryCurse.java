package com.tylermessick.jjkcraft.tool;

import com.tylermessick.jjkcraft.vow.VowSounds;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Inventory Curse: a worm-like curse worn around the body with a 27-slot belly (Design tab). Its contents live on the
 * item (minecraft:container), so it holds anything, unique tools included, wherever it goes; only itself cannot go in.
 */
public final class InventoryCurse {
    private InventoryCurse() {}

    public static final int SLOTS = 27;

    static boolean open(ServerPlayer p, InteractionHand hand) {
        ItemStack curse = p.getItemInHand(hand);
        Belly belly = new Belly(curse, p);
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.threeRows(id, inv, belly),
                Component.translatable("item.jjkcraft.inventory_curse")));
        p.level().playSound(null, p.blockPosition(), VowSounds.BASKET.get(), SoundSource.PLAYERS, 0.8f, 0.6f);
        return true;
    }

    /** The belly: a 27-slot container written back to the item on every change. */
    static final class Belly extends SimpleContainer {
        final ItemStack curse;
        final Player holder;
        boolean loading;

        Belly(ItemStack curse, Player holder) {
            super(SLOTS);
            this.curse = curse;
            this.holder = holder;
            loading = true;
            NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
            curse.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
            for (int i = 0; i < SLOTS; i++) setItem(i, items.get(i));
            loading = false;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack s) {
            return !ToolEffects.is(s, CursedTools.S_INVENTORY);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (loading) return;
            for (int i = 0; i < SLOTS; i++) {
                ItemStack s = getItem(i);
                if (ToolEffects.is(s, CursedTools.S_INVENTORY)) { // it cannot swallow itself
                    removeItemNoUpdate(i);
                    if (!holder.getInventory().add(s)) holder.drop(s, false);
                }
            }
            NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
            for (int i = 0; i < SLOTS; i++) items.set(i, getItem(i));
            curse.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        }

        @Override
        public boolean stillValid(Player p) {
            return p == holder && p.isAlive() && (p.getInventory().contains(curse) || p.containerMenu != p.inventoryMenu);
        }
    }
}
