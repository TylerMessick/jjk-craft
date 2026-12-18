package com.tylermessick.jjkcraft.world;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** Cursed Cores (curse drops; core grade = curse grade), the Cursed Forge's material (Design tab, Cursed tools). */
public final class WorldItems {
    private WorldItems() {}

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, JjkCraft.MOD_ID);

    public static final DeferredHolder<Item, Item> CORE_G4 = core("cursed_core_g4", Rarity.COMMON, false);
    public static final DeferredHolder<Item, Item> CORE_G3 = core("cursed_core_g3", Rarity.COMMON, false);
    public static final DeferredHolder<Item, Item> CORE_G2 = core("cursed_core_g2", Rarity.UNCOMMON, false);
    public static final DeferredHolder<Item, Item> CORE_G1 = core("cursed_core_g1", Rarity.RARE, false);
    public static final DeferredHolder<Item, Item> CORE_SPECIAL = core("cursed_core_special", Rarity.EPIC, true);
    public static final List<DeferredHolder<Item, Item>> CORES = List.of(CORE_G4, CORE_G3, CORE_G2, CORE_G1, CORE_SPECIAL);

    private static DeferredHolder<Item, Item> core(String id, Rarity rarity, boolean foil) {
        return ITEMS.register(id, () -> new Item(new Item.Properties().rarity(rarity)) {
            @Override
            public boolean isFoil(ItemStack stack) {
                return foil || super.isFoil(stack);
            }
        });
    }

    static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(ModRegistries.TAB.getKey())) CORES.forEach(c -> e.accept(c.get()));
        });
    }
}
