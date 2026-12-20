package com.tylermessick.jjkcraft.tool;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The 13 cursed tools (Design tab, Cursed tools): the gear layer. Each holds its own CE, works for Heavenly Restriction,
 * and is an Epic Fight weapon with its own move set (data/jjkcraft/capabilities/weapons/*.json). Stats mirror
 * data/jjkcraft/jjkcraft/tool/*.json (ToolTests checks they agree). Effects live in {@link ToolEffects} (hits) and
 * {@link ToolAbilities} (use). Sources: {@link ToolSources}.
 */
public final class CursedTools {
    private CursedTools() {}

    /** id, grade index (0 = Grade 4 .. 5 = Special), damage, attack speed (per second), unique (one per world). */
    public record Spec(String id, int grade, float damage, float speed, boolean unique) {}

    public static final Map<String, Spec> SPECS = new LinkedHashMap<>();

    static Spec spec(String id, int grade, float damage, float speed, boolean unique) {
        Spec s = new Spec(id, grade, damage, speed, unique);
        SPECS.put(id, s);
        return s;
    }

    public static final Spec S_SLAUGHTER = spec("slaughter_demon", 0, 6, 1.6f, false);
    public static final Spec S_NUNCHAKU = spec("cursed_nunchaku", 1, 5, 2.2f, false);
    public static final Spec S_DRAGON = spec("dragon_bone", 2, 11, 0.8f, false);
    public static final Spec S_KAMUTOKE = spec("kamutoke", 4, 7, 1.4f, true);
    public static final Spec S_KATANA = spec("split_soul_katana", 5, 11, 1.6f, true);
    public static final Spec S_SPEAR = spec("inverted_spear_of_heaven", 5, 9, 1.4f, true);
    public static final Spec S_CHAIN = spec("chain_of_a_thousand_miles", 5, 6, 1.2f, true);
    public static final Spec S_CLOUD = spec("playful_cloud", 5, 8, 1.4f, true);
    public static final Spec S_ROPE = spec("black_rope", 5, 3, 1.6f, true);
    public static final Spec S_INVENTORY = spec("inventory_curse", 5, 0, 4f, true);
    public static final Spec S_BASKET = spec("hollow_wicker_basket", 4, 0, 4f, false);
    public static final Spec S_SPECTACLES = spec("cursed_spectacles", 0, 0, 4f, false);
    public static final Spec S_PRISON = spec("prison_realm", 5, 0, 4f, true);

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, JjkCraft.MOD_ID);

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> SPECTACLES_MATERIAL = MATERIALS.register("cursed_spectacles", () -> {
        Map<ArmorItem.Type, Integer> def = new EnumMap<>(ArmorItem.Type.class);
        for (ArmorItem.Type t : ArmorItem.Type.values()) def.put(t, t == ArmorItem.Type.HELMET ? 1 : 0);
        return new ArmorMaterial(def, 10, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.EMPTY,
                List.of(new ArmorMaterial.Layer(JjkCraft.id("cursed_spectacles"))), 0f, 0f);
    });

    static Rarity rarity(Spec s) {
        return s.grade() >= 5 ? Rarity.EPIC : s.grade() >= 3 ? Rarity.RARE : s.grade() >= 2 ? Rarity.UNCOMMON : Rarity.COMMON;
    }

    static Item.Properties weapon(Spec s) {
        ItemAttributeModifiers mods = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, s.damage() - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, s.speed() - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build();
        return new Item.Properties().stacksTo(1).rarity(rarity(s)).attributes(mods).fireResistant();
    }

    static DeferredItem<Item> weaponItem(Spec s) {
        return ITEMS.register(s.id(), () -> new CursedToolItem(s, weapon(s)));
    }

    public static final DeferredItem<Item> SLAUGHTER_DEMON = weaponItem(S_SLAUGHTER);
    public static final DeferredItem<Item> CURSED_NUNCHAKU = weaponItem(S_NUNCHAKU);
    public static final DeferredItem<Item> DRAGON_BONE = weaponItem(S_DRAGON);
    public static final DeferredItem<Item> KAMUTOKE = weaponItem(S_KAMUTOKE);
    public static final DeferredItem<Item> SPLIT_SOUL_KATANA = weaponItem(S_KATANA);
    public static final DeferredItem<Item> INVERTED_SPEAR = weaponItem(S_SPEAR);
    public static final DeferredItem<Item> CHAIN = weaponItem(S_CHAIN);
    public static final DeferredItem<Item> PLAYFUL_CLOUD = weaponItem(S_CLOUD);
    public static final DeferredItem<Item> BLACK_ROPE = ITEMS.register(S_ROPE.id(),
            () -> new CursedToolItem(S_ROPE, weapon(S_ROPE).durability(ToolAbilities.ROPE_USES)));
    public static final DeferredItem<Item> INVENTORY_CURSE = ITEMS.register(S_INVENTORY.id(),
            () -> new CursedToolItem(S_INVENTORY, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    public static final DeferredItem<Item> HOLLOW_WICKER_BASKET = ITEMS.register(S_BASKET.id(),
            () -> new CursedToolItem(S_BASKET, new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final DeferredItem<Item> CURSED_SPECTACLES = ITEMS.register(S_SPECTACLES.id(),
            () -> new SpectaclesItem(SPECTACLES_MATERIAL, new Item.Properties().stacksTo(1).durability(0)));
    public static final DeferredItem<Item> PRISON_REALM = ITEMS.register(S_PRISON.id(),
            () -> new CursedToolItem(S_PRISON, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    public static boolean isTool(String id) {
        return SPECS.containsKey(id);
    }

    public static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        MATERIALS.register(modBus);
        com.tylermessick.jjkcraft.tool.forge.CursedForge.init(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(ModRegistries.TAB.getKey())) {
                for (var h : ITEMS.getEntries()) e.accept(h.get());
            }
        });
        ToolEffects.init();
        if (FMLEnvironment.dist.isClient()) com.tylermessick.jjkcraft.client.tools.ToolsClient.init(modBus);
    }

    /** Spectacles: a helmet-slot cursed tool (Grade 4). */
    public static final class SpectaclesItem extends ArmorItem {
        public SpectaclesItem(Holder<ArmorMaterial> m, Item.Properties p) {
            super(m, ArmorItem.Type.HELMET, p);
        }

        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack s, Item.TooltipContext c, List<net.minecraft.network.chat.Component> l,
                                    net.minecraft.world.item.TooltipFlag f) {
            CursedToolItem.tooltip(S_SPECTACLES, l);
        }
    }
}
