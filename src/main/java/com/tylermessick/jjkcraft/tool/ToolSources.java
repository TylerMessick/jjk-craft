package com.tylermessick.jjkcraft.tool;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.world.CurseExorcisedEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where the Grade 1 and Special cursed tools come from. Each is a unique drop, one per world (the ledger,
 * SavedData "jjkcraft_tool_ledger"). Their canon sources (tool/*.json "source") are M6/M7 bosses, events and vaults;
 * until those exist, each drops from the Special-grade wanderer curse that stands in for its source:
 * <pre>
 * split_soul_katana            boss:rootmaw (M6)              grave_bloom (a flowering curse, as the Rootmaw is)
 * inverted_spear, chain        vault:veiled_star_temple (M6)  veil_keeper (one each, the spear first)
 * kamutoke, prison_realm       event:shibuya (M7)             shibuya_conductor (one each, Kamutoke first)
 * playful_cloud                event:culling_game (M7)        wanderer_of_ruin
 * black_rope                   event:night_parade (M7)        night_parade_herald
 * inventory_curse              quest:heavenly_restriction     any Special curse exorcised by a Heavenly Restriction player
 * </pre>
 * Grade 4 to 2 tools are forged (Cursed Forge); the Hollow Wicker Basket (shop:kyoto, M6) is forged meanwhile.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class ToolSources {
    private ToolSources() {}

    public static final Map<String, List<String>> INTERIM = Map.of(
            "grave_bloom", List.of("split_soul_katana"),
            "veil_keeper", List.of("inverted_spear_of_heaven", "chain_of_a_thousand_miles"),
            "shibuya_conductor", List.of("kamutoke", "prison_realm"),
            "wanderer_of_ruin", List.of("playful_cloud"),
            "night_parade_herald", List.of("black_rope"));

    public static final class Ledger extends SavedData {
        final Set<String> released = new HashSet<>();

        public static Ledger get(MinecraftServer s) {
            return s.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Ledger::new, Ledger::load), "jjkcraft_tool_ledger");
        }

        static Ledger load(CompoundTag t, HolderLookup.Provider p) {
            Ledger l = new Ledger();
            for (Tag x : t.getList("released", Tag.TAG_STRING)) l.released.add(x.getAsString());
            return l;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
            ListTag l = new ListTag();
            for (String s : released) l.add(StringTag.valueOf(s));
            t.put("released", l);
            return t;
        }

        public boolean released(String id) {
            return released.contains(id);
        }

        /** Marks a unique tool as out in the world; false if it already was. */
        public boolean release(String id) {
            if (!released.add(id)) return false;
            setDirty();
            return true;
        }

        public void forget() {
            released.clear();
            setDirty();
        }
    }

    /** The next unique tool a source still holds, released into the world, or empty. */
    static ItemStack next(MinecraftServer s, List<String> ids) {
        Ledger l = Ledger.get(s);
        for (String id : ids) {
            if (l.released(id)) continue;
            l.release(id);
            return new ItemStack(BuiltInRegistries.ITEM.get(JjkCraft.id(id)));
        }
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    static void onExorcised(CurseExorcisedEvent e) {
        if (!(e.curse().level() instanceof ServerLevel level)) return;
        ItemStack drop = ItemStack.EMPTY;
        List<String> ids = INTERIM.get(e.curseId());
        if (ids != null) drop = next(level.getServer(), ids);
        if (drop.isEmpty() && e.grade() >= 5 && e.player() != null
                && e.player().getData(ModAttachments.SORCERER).origin == Origin.HEAVENLY_RESTRICTION) {
            drop = next(level.getServer(), List.of("inventory_curse"));
        }
        if (drop.isEmpty()) return;
        BlockPos p = e.pos();
        ItemEntity it = new ItemEntity(level, p.getX() + 0.5, p.getY() + 0.8, p.getZ() + 0.5, drop);
        it.setGlowingTag(true);
        it.setUnlimitedLifetime();
        level.addFreshEntity(it);
        if (e.player() != null) e.player().sendSystemMessage(Component.translatable("jjkcraft.tool.unique_drop", drop.getHoverName())
                .withStyle(ChatFormatting.GOLD));
    }
}
