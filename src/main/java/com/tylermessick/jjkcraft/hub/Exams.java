package com.tylermessick.jjkcraft.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Promotion exams (Design tab, Grades: each grade above 3 needs a scripted fight with an examiner at Jujutsu High).
 * The grade table's "exam" names the exam for entering each grade; it is due once the XP to next is earned. Bringing the
 * examiner to its yield point promotes the examinee; dropping to 2 HP, leaving the arena or running out of time sends
 * them out of the arena with their grade unchanged.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Exams {
    private Exams() {}

    /** HP at or under which the examinee is stopped and sent out (the exam never kills). */
    public static final float LOSE_AT_HP = 2f;

    public static HubData hub(Player p) {
        return p.getData(HubReg.HUB);
    }

    public static boolean inExam(Player p) {
        return !hub(p).exam.isEmpty();
    }

    /** Right-click on the examiner: start the due exam, or say what is missing. */
    public static void interact(ServerPlayer p, ExaminerEntity ex) {
        if (ex.mode() != ExaminerEntity.IDLE) return;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        String due = Progression.examDue(d);
        if (due == null) {
            if (!d.awakened()) p.displayClientMessage(Component.translatable("jjkcraft.hub.exam_unawakened"), true);
            else if (d.gradeIndex >= 5) p.displayClientMessage(Component.translatable("jjkcraft.hub.exam_top"), true);
            else {
                long need = GameData.grade(d.gradeIndex).xpNext() - d.xp;
                p.displayClientMessage(Component.translatable("jjkcraft.hub.exam_need_xp", Math.max(0, need),
                        Component.translatable("grade.jjkcraft." + (d.gradeIndex + 1))), true);
            }
            return;
        }
        start(p, ex, due);
    }

    /** Starts {@code examId} against {@code ex}. Returns false if the exam is unknown or the examiner is busy. */
    public static boolean start(ServerPlayer p, ExaminerEntity ex, String examId) {
        HubTables.Exam exam = HubTables.exam(examId);
        if (exam == null || ex.mode() == ExaminerEntity.FIGHT) return false;
        HubData h = hub(p);
        h.exam = examId;
        h.examUntil = p.level().getGameTime() + exam.timeT();
        HubSite site = HubSite.get(p.server);
        h.examReturn = site.placed() && ex.home().closerThan(site.arenaCenter(), 30) ? site.arenaExit() : p.blockPosition();
        if (site.placed() && ex.home().closerThan(site.arenaCenter(), 30)) {
            BlockPos s = site.arenaStart();
            p.teleportTo((ServerLevel) ex.level(), s.getX() + 0.5, s.getY(), s.getZ() + 0.5, 0f, 0f);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ex.getEyePosition());
        }
        ex.begin(p, exam);
        if (p.connection != null) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(8, 40, 12));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("jjkcraft.hub.exam_title")));
            int grade = p.getData(ModAttachments.SORCERER).gradeIndex + 1;
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("jjkcraft.hub.exam_sub",
                    Component.translatable("grade.jjkcraft." + grade))));
        }
        p.level().playSound(null, ex.blockPosition(), HubReg.EXAM_BEGIN.get(), SoundSource.HOSTILE, 1.2f, 1f);
        HubNet.syncHud(p);
        return true;
    }

    /** Ends the examinee's exam: a win promotes, a loss sends them to the arena exit. */
    public static void finish(ServerPlayer p, ExaminerEntity ex, boolean won) {
        HubData h = hub(p);
        if (h.exam.isEmpty()) {
            if (ex != null) ex.end(won);
            return;
        }
        h.exam = "";
        if (ex != null) ex.end(won);
        if (won) {
            Progression.promote(p, false);
            Progression.check(p);
        } else {
            BlockPos out = h.examReturn;
            if (out != null && !out.equals(BlockPos.ZERO) && p.level() instanceof ServerLevel sl && p.isAlive()) {
                p.teleportTo(sl, out.getX() + 0.5, out.getY(), out.getZ() + 0.5, p.getYRot(), 0f);
            }
            if (p.isAlive()) p.setHealth(Math.max(p.getHealth(), p.getMaxHealth() * 0.5f));
            p.displayClientMessage(Component.translatable("jjkcraft.hub.exam_failed"), false);
        }
        HubNet.syncHud(p);
    }

    static ExaminerEntity examinerOf(ServerPlayer p) {
        for (ExaminerEntity e : p.serverLevel().getEntitiesOfClass(ExaminerEntity.class, p.getBoundingBox().inflate(64),
                x -> p.getUUID().equals(x.examinee()))) return e;
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onDamage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inExam(p)) return;
        if (p.getHealth() - e.getAmount() <= LOSE_AT_HP) {
            e.setCanceled(true);
            finish(p, examinerOf(p), false);
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && inExam(p)) finish(p, examinerOf(p), false);
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        HubData h = hub(p);
        if (!h.exam.isEmpty() && p.level().getGameTime() > h.examUntil) finish(p, examinerOf(p), false);
        if (p.tickCount % 40 == 7) Progression.check(p);
    }
}
