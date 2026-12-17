package com.tylermessick.jjkcraft.core;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Grade bonus HP and Heavenly Restriction body stats, as attribute modifiers that are rebuilt on every change. */
public final class Stats {
    private Stats() {}

    private static final ResourceLocation GRADE_HP = JjkCraft.id("grade_hp");
    private static final ResourceLocation HR_DAMAGE = JjkCraft.id("hr_damage");
    private static final ResourceLocation HR_SPEED = JjkCraft.id("hr_speed");
    private static final ResourceLocation HR_ARMOR = JjkCraft.id("hr_armor");

    public static void apply(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        boolean awake = d.awakened();
        set(p, Attributes.MAX_HEALTH, GRADE_HP, awake ? GameData.grade(d.gradeIndex).bonusHp() : 0, AttributeModifier.Operation.ADD_VALUE);
        boolean hr = d.origin == Origin.HEAVENLY_RESTRICTION;
        GameData.Origins o = GameData.origins();
        set(p, Attributes.ATTACK_DAMAGE, HR_DAMAGE, hr ? o.hrDamage() : 0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, Attributes.MOVEMENT_SPEED, HR_SPEED, hr ? o.hrSpeed() : 0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, Attributes.ARMOR, HR_ARMOR, hr ? o.hrArmor() : 0, AttributeModifier.Operation.ADD_VALUE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        float max = d.origin.hasCe() ? GameData.grade(d.gradeIndex).maxCe() : 0;
        if (d.ce > max) d.ce = max;
    }

    private static void set(ServerPlayer p, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(id);
        if (amount != 0) inst.addPermanentModifier(new AttributeModifier(id, amount, op));
    }
}
