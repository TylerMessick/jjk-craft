package com.tylermessick.jjkcraft.hub;

import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.Grade;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Stats;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

/**
 * Sorcerer XP and grade promotion (Design tab, Grades; Build spec grade table). XP to next is per grade: a promotion
 * spends it and keeps the rest. A grade whose row names no exam (Grade 3) is reached as soon as the XP is there; the
 * others wait for their exam at Jujutsu High ({@link Exams}).
 */
public final class Progression {
    private Progression() {}

    /** Adds Sorcerer XP (missions, exorcisms, Black Flashes) and promotes when no exam stands in the way. */
    public static void addXp(ServerPlayer p, long amount) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        int before = d.gradeIndex;
        com.tylermessick.jjkcraft.world.Exorcism.grantXp(p, Math.max(0, amount));   // one promotion rule with the world system
        if (d.gradeIndex != before) fanfare(p);
    }

    /** Promotes while the XP covers the next grade and that grade needs no exam. Returns true if the grade changed. */
    public static boolean check(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (!d.awakened() || !GameData.loaded()) return false;
        boolean changed = false;
        while (d.gradeIndex < 5) {
            Grade cur = GameData.grade(d.gradeIndex);
            Grade next = GameData.grade(d.gradeIndex + 1);
            if (cur.xpNext() <= 0 || d.xp < cur.xpNext() || !"none".equals(next.exam())) break;
            promote(p, false);
            changed = true;
        }
        return changed;
    }

    /** The exam id that stands between the player and the next grade, or null when none is due (XP short, top grade, or no exam). */
    public static String examDue(SorcererData d) {
        if (!d.awakened() || d.gradeIndex >= 5) return null;
        Grade cur = GameData.grade(d.gradeIndex);
        Grade next = GameData.grade(d.gradeIndex + 1);
        if ("none".equals(next.exam()) || d.xp < cur.xpNext()) return null;
        return next.exam();
    }

    /** Grade +1, spending that grade's XP; title card and fanfare unless quiet. */
    public static void promote(ServerPlayer p, boolean quiet) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.gradeIndex >= 5) return;
        long cost = GameData.grade(d.gradeIndex).xpNext();
        d.xp = Math.max(0, d.xp - cost);
        d.gradeIndex++;
        Stats.apply(p);
        d.ce = Math.min(CeSystem.maxCe(d), d.ce);
        CeSystem.sync(p, true);
        if (!quiet) fanfare(p);
    }

    static void fanfare(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (p.connection != null) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(6, 50, 14));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("jjkcraft.hub.promoted")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("grade.jjkcraft." + d.gradeIndex)));
            p.level().playSound(null, p.blockPosition(), HubReg.PROMOTED.get(), SoundSource.PLAYERS, 1f, 1f);
        }
    }
}
