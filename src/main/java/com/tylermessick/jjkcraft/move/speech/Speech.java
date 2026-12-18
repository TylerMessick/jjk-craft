package com.tylermessick.jjkcraft.move.speech;

import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Collection;

/**
 * Throat Strain (Design tab, Cursed Speech): every command adds its strain (doubled when the command lands on anyone of a
 * higher grade than the caster). Strain drains once the caster has been quiet for {@link #DECAY_DELAY_T}. A command that
 * would push strain past 100 overflows instead: the voice breaks (the command never lands), the caster coughs blood,
 * takes 6 HP and loses speech for 30 s. A command that brings strain to exactly 100 still lands, then overflows the same
 * way. Throat Syrup clears 50 strain.
 */
public final class Speech {
    private Speech() {}

    public static final int MAX = 100, OVERFLOW_HP = 6, SILENCE_T = 600, DECAY_DELAY_T = 60, DECAY_EVERY_T = 4, SYRUP = 50;

    /** The strain this command costs against these targets: doubled if any of them outranks the caster. */
    public static int effective(ServerPlayer caster, int base, Collection<? extends Entity> targets) {
        int own = TechB.gradeOf(caster);
        for (Entity e : targets) if (TechB.gradeOf(e) > own) return base * 2;
        return base;
    }

    /** VALIDATE for commands: silenced, or an overflow (which happens right here, before anything is spent). */
    public static CastPipeline.Reject precheck(ServerPlayer caster, int strain) {
        long now = caster.level().getGameTime();
        TechBData b = TechB.data(caster);
        if (b.silenced(now)) {
            caster.displayClientMessage(Component.translatable("jjkcraft.cursed_speech.silenced", (b.silenceUntil - now + 19) / 20), true);
            return CastPipeline.Reject.SILENCED;
        }
        SorcererData d = caster.getData(ModAttachments.SORCERER);
        if (d.throatStrain + strain > MAX) {
            overflow(caster);
            return CastPipeline.Reject.SILENCED;
        }
        return CastPipeline.Reject.NONE;
    }

    /** Adds a landed command's strain; at 100 the throat gives out right after the word. */
    public static void spend(ServerPlayer caster, int strain) {
        SorcererData d = caster.getData(ModAttachments.SORCERER);
        TechBData b = TechB.data(caster);
        d.throatStrain = Math.min(MAX, d.throatStrain + strain);
        b.lastCommand = caster.level().getGameTime();
        if (d.throatStrain >= MAX) {
            com.tylermessick.jjkcraft.move.Scheduler.schedule(caster.getUUID(), 6, () -> { if (caster.isAlive()) overflow(caster); });
        }
        TechB.sync(caster, false);
    }

    /** The throat gives out: blood, 6 HP, 30 s of silence, strain pinned at 100 (it drains from there). */
    public static void overflow(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        TechBData b = TechB.data(p);
        long now = p.level().getGameTime();
        d.throatStrain = MAX;
        b.lastCommand = now;
        b.silenceUntil = now + SILENCE_T;
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().magic(), OVERFLOW_HP);
        ServerLevel l = (ServerLevel) p.level();
        SpellFx fx = SpellFx.create(l, CsFx.COUGH, "cursed_speech", p.position());
        fx.setOwner(p);
        fx.setFollow(p);
        fx.setLife(34);
        l.addFreshEntity(fx);
        Owned.add(p.getUUID(), fx);
        Moves.play(l, p.getEyePosition(), "jjkcraft:cursed_speech.cough", 1f, 1f);
        p.displayClientMessage(Component.translatable("jjkcraft.cursed_speech.overflow"), true);
        TechB.sync(p, true);
    }

    /** Every server tick for players: strain drains after a pause. */
    public static void tick(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.throatStrain <= 0) return;
        long now = p.level().getGameTime();
        TechBData b = TechB.data(p);
        if (now - b.lastCommand >= DECAY_DELAY_T && now % DECAY_EVERY_T == 0) {
            d.throatStrain--;
            TechB.sync(p, false);
        }
    }

    /** Throat Syrup: clears {@link #SYRUP} strain. Returns true if there was strain to clear. */
    public static boolean syrup(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.throatStrain <= 0) return false;
        d.throatStrain = Math.max(0, d.throatStrain - SYRUP);
        TechB.sync(p, true);
        return true;
    }
}
