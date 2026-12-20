package com.tylermessick.jjkcraft.tool.forge;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Cursed Forge recipes: Cursed Cores (curse drops, core grade = curse grade) plus vanilla metals (Design tab). Grade 4
 * to 2 tools; the Hollow Wicker Basket (Kyoto shop at M6) is forged here meanwhile.
 */
public final class ForgeRecipes {
    private ForgeRecipes() {}

    public record Part(String item, int count) {
        public Item get() {
            return BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(item));
        }
    }

    public record Recipe(String result, List<Part> parts) {
        public Item item() {
            return BuiltInRegistries.ITEM.get(JjkCraft.id(result));
        }
    }

    public static final List<Recipe> ALL = List.of(
            new Recipe("slaughter_demon", List.of(new Part("jjkcraft:cursed_core_g4", 2), new Part("minecraft:iron_ingot", 3), new Part("minecraft:leather", 1))),
            new Recipe("cursed_spectacles", List.of(new Part("jjkcraft:cursed_core_g4", 1), new Part("minecraft:glass_pane", 2), new Part("minecraft:iron_nugget", 4))),
            new Recipe("cursed_nunchaku", List.of(new Part("jjkcraft:cursed_core_g3", 2), new Part("minecraft:iron_ingot", 2), new Part("minecraft:chain", 2))),
            new Recipe("dragon_bone", List.of(new Part("jjkcraft:cursed_core_g2", 3), new Part("minecraft:bone_block", 2), new Part("minecraft:iron_block", 1))),
            new Recipe("hollow_wicker_basket", List.of(new Part("jjkcraft:cursed_core_g1", 1), new Part("minecraft:bamboo", 12), new Part("minecraft:string", 4))));

    public static int have(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    public static boolean canForge(Inventory inv, Recipe r) {
        if (inv.player.getAbilities().instabuild) return true;
        for (Part p : r.parts()) if (have(inv, p.get()) < p.count()) return false;
        return true;
    }

    /** Takes the parts and returns the forged tool, or empty if the parts are not all there. */
    public static ItemStack forge(Inventory inv, Recipe r) {
        if (!canForge(inv, r)) return ItemStack.EMPTY;
        if (!inv.player.getAbilities().instabuild) {
            for (Part p : r.parts()) {
                int left = p.count();
                Item it = p.get();
                for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
                    ItemStack s = inv.getItem(i);
                    if (!s.is(it)) continue;
                    int take = Math.min(left, s.getCount());
                    s.shrink(take);
                    left -= take;
                }
            }
        }
        return new ItemStack(r.item());
    }

    static Item airIfMissing(Item i) {
        return i == null ? Items.AIR : i;
    }
}
