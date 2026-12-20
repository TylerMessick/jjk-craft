package com.tylermessick.jjkcraft.tool.forge;

import com.tylermessick.jjkcraft.vow.VowSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The forge's menu: the player's inventory below, the recipe list above. Button i (0..n-1) selects a recipe; button
 * 100 forges the selected one, taking its parts from the inventory (vanilla's container button packet carries both).
 */
public class ForgeMenu extends AbstractContainerMenu {
    public static final int FORGE = 100;
    final ContainerLevelAccess access;
    final Inventory inv;
    final DataSlot selected = DataSlot.standalone();

    public ForgeMenu(int id, Inventory inv) {
        this(id, inv, ContainerLevelAccess.NULL);
    }

    public ForgeMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(CursedForge.MENU.get(), id);
        this.access = access;
        this.inv = inv;
        addDataSlot(selected);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 116 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, 174));
    }

    public int selected() {
        return selected.get();
    }

    public Inventory inventory() {
        return inv;
    }

    @Override
    public boolean clickMenuButton(Player p, int id) {
        if (id >= 0 && id < ForgeRecipes.ALL.size()) {
            selected.set(id);
            return true;
        }
        if (id == FORGE) {
            ForgeRecipes.Recipe r = ForgeRecipes.ALL.get(Math.max(0, Math.min(ForgeRecipes.ALL.size() - 1, selected.get())));
            ItemStack out = ForgeRecipes.forge(inv, r);
            if (out.isEmpty()) return false;
            if (!inv.add(out)) p.drop(out, false);
            access.execute((level, pos) -> {
                level.playSound(null, pos, VowSounds.FORGE.get(), SoundSource.BLOCKS, 1.2f, 1f);
                if (level instanceof ServerLevel sl)
                    sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 24, 0.3, 0.2, 0.3, 0.02);
            });
            broadcastChanges();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return stillValid(access, p, CursedForge.FORGE.get());
    }
}
