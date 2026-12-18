package com.tylermessick.jjkcraft.world;

import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.Grade;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Stats;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/**
 * What exorcising a curse does (Design tab): the chunk's Negative Energy drops by the curse's grade, the credited
 * player gets Sorcerer XP by grade (xpForCurseKill = {25, 80, 250, 700, 2000, 6000}), and a
 * {@link CurseExorcisedEvent} goes out for missions and stats. Awakening on a Grade 4 kill is the tag
 * jjkcraft:awakening_triggers (core Events), which runs first, so a non-sorcerer's first kill also pays XP.
 */
public final class Exorcism {
    private Exorcism() {}

    /** Called once per curse death, server side, after vanilla death handling. */
    public static void onExorcised(CurseEntity curse, DamageSource src) {
        if (!(curse.level() instanceof ServerLevel l)) return;
        int grade = curse.grade();
        BlockPos pos = curse.blockPosition();
        NegativeEnergy.exorcise(l, pos, grade);
        ServerPlayer p = creditOf(curse, src);
        int xp = 0;
        if (p != null) {
            xp = CeMath.xpForCurseKill(grade);
            grantXp(p, xp);
        }
        NeoForge.EVENT_BUS.post(new CurseExorcisedEvent(curse, grade, p, pos, xp));
    }

    /** The player who gets the credit: the killer, a killer pet's or shikigami's owner, or the last player to hurt it. */
    @Nullable
    public static ServerPlayer creditOf(LivingEntity victim, DamageSource src) {
        Entity e = src.getEntity();
        if (e instanceof ServerPlayer sp) return sp;
        if (e instanceof OwnableEntity o && o.getOwner() instanceof ServerPlayer sp) return sp;
        LivingEntity k = victim.getKillCredit();
        if (k instanceof ServerPlayer sp) return sp;
        if (k instanceof OwnableEntity o && o.getOwner() instanceof ServerPlayer sp) return sp;
        return null;
    }

    /**
     * Adds Sorcerer XP. A grade whose next step needs no exam (Grade 4 to Grade 3) is reached on XP alone: the XP to
     * next is spent and the player is promoted. Higher grades wait at their XP for the promotion exam.
     */
    public static void grantXp(ServerPlayer p, long amount) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.xp += amount;
        boolean promoted = false;
        while (d.awakened() && d.gradeIndex < GameData.gradeCount() - 1) {
            Grade cur = GameData.grade(d.gradeIndex), next = GameData.grade(d.gradeIndex + 1);
            if (cur.xpNext() <= 0 || d.xp < cur.xpNext() || !"none".equals(next.exam())) break;
            d.xp -= cur.xpNext();
            d.gradeIndex++;
            promoted = true;
        }
        if (promoted) {
            Stats.apply(p);
            p.sendSystemMessage(Component.translatable("jjkcraft.promoted",
                    Component.translatable("grade.jjkcraft." + d.gradeIndex).withStyle(ChatFormatting.AQUA)));
        }
        CeSystem.sync(p, true);
    }
}
