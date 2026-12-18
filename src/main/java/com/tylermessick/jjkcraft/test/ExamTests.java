package com.tylermessick.jjkcraft.test;

import com.mojang.authlib.GameProfile;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.FingerBearer;
import com.tylermessick.jjkcraft.hub.CursedFingerItem;
import com.tylermessick.jjkcraft.hub.ExaminerEntity;
import com.tylermessick.jjkcraft.hub.Exams;
import com.tylermessick.jjkcraft.hub.HubReg;
import com.tylermessick.jjkcraft.hub.HubTables;
import com.tylermessick.jjkcraft.hub.Progression;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * M4 acceptance (Build spec section 10): ExamTests.passPromotes. Plus: losing an exam keeps the grade, Grade 3 needs no
 * exam, a non-Vessel eating a finger takes 20 HP, and the Finger Bearer turns at half HP.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExamTests {
    private ExamTests() {}

    static ServerPlayer examinee(GameTestHelper h, int grade, long xp) {
        FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "jjk-exam")) {
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return false;
            }
        };
        p.setPos(h.absoluteVec(new Vec3(1.5, 1, 1.5)));
        try { // a new player is spawn-invulnerable for 60 ticks; these tests hurt it at once
            var f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.origin = Origin.SORCERER;
        d.gradeIndex = grade;
        d.xp = xp;
        d.technique = JjkCraft.id("limitless");
        d.ce = CeSystem.maxCe(d);
        return p;
    }

    static ExaminerEntity examiner(GameTestHelper h) {
        ExaminerEntity ex = HubReg.EXAMINER.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(3.5, 1, 3.5));
        ex.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(ex);
        return ex;
    }

    @GameTest(template = "empty")
    public static void passPromotes(GameTestHelper h) {
        h.assertTrue(GameData.loaded() && HubTables.loaded(), "grades.json / exams.json not loaded");
        long need = GameData.grade(1).xpNext();
        ServerPlayer p = examinee(h, 1, need + 40);
        String due = Progression.examDue(p.getData(ModAttachments.SORCERER));
        h.assertTrue("exam_g2".equals(due), "Grade 3 with " + need + " XP should owe exam_g2, got " + due);
        ExaminerEntity ex = examiner(h);
        h.assertTrue(Exams.start(p, ex, due), "exam did not start");
        h.assertTrue(Exams.inExam(p) && ex.mode() == ExaminerEntity.FIGHT, "examiner is not fighting");
        // someone else's blows do nothing
        ServerPlayer other = examinee(h, 1, 0);
        ex.hurt(other.damageSources().playerAttack(other), 30);
        h.assertTrue(ex.getHealth() == ex.getMaxHealth(), "a bystander hurt the examiner");
        for (int i = 0; i < 60 && Exams.inExam(p); i++) {
            ex.invulnerableTime = 0;
            ex.hurt(p.damageSources().playerAttack(p), 12);
        }
        SorcererData d = p.getData(ModAttachments.SORCERER);
        h.assertTrue(!Exams.inExam(p), "exam still running after the examiner yielded");
        h.assertTrue(d.gradeIndex == 2, "a won exam_g2 should promote to Grade 2 (index 2), got " + d.gradeIndex);
        h.assertTrue(d.xp == 40, "promotion should spend " + need + " XP and keep the rest, left " + d.xp);
        h.assertTrue(ex.isAlive() && ex.mode() == ExaminerEntity.YIELDED, "the examiner yields, it does not die");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void loseKeepsGrade(GameTestHelper h) {
        ServerPlayer p = examinee(h, 1, GameData.grade(1).xpNext());
        ExaminerEntity ex = examiner(h);
        h.assertTrue(Exams.start(p, ex, "exam_g2"), "exam did not start");
        p.setHealth(3f);
        p.hurt(ex.damageSources().mobAttack(ex), 5f);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        h.assertTrue(!Exams.inExam(p), "dropping to 2 HP should end the exam");
        h.assertTrue(p.isAlive() && p.getHealth() >= p.getMaxHealth() * 0.5f - 0.01f, "the examinee is sent out healed, never killed");
        h.assertTrue(d.gradeIndex == 1, "a lost exam keeps the grade, got " + d.gradeIndex);
        h.assertTrue(ex.mode() == ExaminerEntity.IDLE, "the examiner resets after a loss");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void grade3NeedsNoExam(GameTestHelper h) {
        ServerPlayer p = examinee(h, 0, 0);
        Progression.addXp(p, GameData.grade(0).xpNext() + 5);
        h.assertTrue(p.getData(ModAttachments.SORCERER).gradeIndex == 1, "Grade 4 -> Grade 3 has no exam: XP alone promotes");
        Progression.addXp(p, GameData.grade(1).xpNext() * 2);
        h.assertTrue(p.getData(ModAttachments.SORCERER).gradeIndex == 1, "Grade 2 waits for exam_g2 whatever the XP");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void nonVesselFingerHurts(GameTestHelper h) {
        ServerPlayer p = examinee(h, 2, 0);
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(40);
        p.setHealth(40);
        boolean vessel = CursedFingerItem.eat(p, 0);
        h.assertTrue(!vessel && Math.abs(p.getHealth() - 20f) < 0.6f, "a non-Vessel takes 20 HP, health now " + p.getHealth());
        h.assertTrue(p.getData(ModAttachments.SORCERER).fingers == 0, "a non-Vessel gains no finger");
        p.getData(ModAttachments.SORCERER).origin = Origin.VESSEL;
        CursedFingerItem.eat(p, 3);
        CursedFingerItem.eat(p, 3);
        h.assertTrue(p.getData(ModAttachments.SORCERER).fingers == 1, "a Vessel counts each finger once");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void bearerTurnsAtHalf(GameTestHelper h) {
        FingerBearer b = (FingerBearer) CurseEntities.type("finger_bearer").create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        b.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(b);
        h.runAfterDelay(3, () -> {
            h.assertTrue(Math.abs(b.getMaxHealth() - 300f) < 0.5f, "Finger Bearer max HP should be 300 alone, got " + b.getMaxHealth());
            h.assertTrue(Math.abs(FingerBearer.scaledHp(300, 3) - 660f) < 0.5f, "two extra players: +120%");
            b.setHealth(b.getMaxHealth() * 0.51f);
        });
        h.runAfterDelay(6, () -> h.assertTrue(b.phase() == 1, "still Phase 1 above half"));
        h.runAfterDelay(8, () -> b.setHealth(b.getMaxHealth() * 0.49f));
        h.runAfterDelay(12, () -> {
            h.assertTrue(b.phase() == 2 && b.transforming(), "Phase 2 starts at half HP with the transformation");
            float hp = b.getHealth();
            b.invulnerableTime = 0;
            b.hurt(h.getLevel().damageSources().magic(), 20);
            h.assertTrue(b.getHealth() == hp, "no damage during the phase change");
            com.tylermessick.jjkcraft.cinematic.CinematicLock.stop(b);
            b.discard();
            h.succeed();
        });
    }
}
