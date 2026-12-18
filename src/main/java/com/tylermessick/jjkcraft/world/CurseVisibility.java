package com.tylermessick.jjkcraft.world;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

/**
 * Who can see curses (Design tab, Awakening): a non-sorcerer (origin NON_SORCERER, not awakened) sees them only as a
 * faint heat shimmer and takes fear damage from them; any awakened origin (Heavenly Restriction included) sees them,
 * and so does anyone wearing a head item in the tag jjkcraft:reveals_curses (Cursed Spectacles fill it at M5).
 * Works on both sides: the client reads its own synced SorcererData.
 */
public final class CurseVisibility {
    private CurseVisibility() {}

    public static final ResourceKey<DamageType> FEAR = ResourceKey.create(Registries.DAMAGE_TYPE, JjkCraft.id("fear"));
    public static final TagKey<Item> REVEALS_CURSES = TagKey.create(Registries.ITEM, JjkCraft.id("reveals_curses"));

    public static boolean seesCurses(LivingEntity e) {
        if (!(e instanceof Player p)) return true;
        if (p.getData(ModAttachments.SORCERER).awakened()) return true;
        return p.getItemBySlot(EquipmentSlot.HEAD).is(REVEALS_CURSES);
    }

    /** Fear damage from an unseen curse (bypasses armor: you cannot guard against what you cannot see). */
    public static DamageSource fear(Entity curse) {
        return new DamageSource(curse.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(FEAR), curse);
    }
}
