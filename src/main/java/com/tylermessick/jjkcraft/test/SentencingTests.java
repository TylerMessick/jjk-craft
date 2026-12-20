package com.tylermessick.jjkcraft.test;

import com.mojang.authlib.GameProfile;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.sentencing.ActionLog;
import com.tylermessick.jjkcraft.sentencing.Court;
import com.tylermessick.jjkcraft.sentencing.Court.Verdict;
import com.tylermessick.jjkcraft.sentencing.Sanctions;
import com.tylermessick.jjkcraft.sentencing.Trial;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Deadly Sentencing's trial (Design tab): the verdict is scored on the defendant's record, not on luck. A villager
 * killed by the defendant (recorded by the action log from the real death) is a Confiscation; a clean record is Not
 * Guilty; two murdered players a Death Penalty; the answers move the score the way the Court table says. And the
 * whole trial run as the domain core runs it: the charge read from the record, both answers, the verdict landing on
 * the cinematic's impact (Confiscation seals the defendant's technique moves).
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SentencingTests {
    private SentencingTests() {}

    static ServerPlayer plain(GameTestHelper h, String name) {
        return new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), name)) {
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return false;
            }
        };
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void verdictUsesLogs(GameTestHelper h) {
        ServerPlayer killer = plain(h, "jjk-test-killer"), clean = plain(h, "jjk-test-clean"), murderer = plain(h, "jjk-test-murderer");
        ActionLog log = ActionLog.get(h.getLevel().getServer());
        for (ServerPlayer p : List.of(killer, clean, murderer)) log.clear(p.getUUID());
        // the killer really kills a villager: the log takes it from the death
        Villager v = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        v.hurt(h.getLevel().damageSources().playerAttack(killer), 1000f);
        h.assertFalse(v.isAlive(), "the villager must die");
        List<ActionLog.Entry> rec = ActionLog.recent(killer);
        h.assertTrue(rec.stream().anyMatch(e -> e.kind() == ActionLog.Kind.VILLAGER_KILL), "the villager's death is on the killer's record: " + rec);
        Court.Count charge = Court.charge(rec);
        h.assertTrue(charge != null && charge.kind() == ActionLog.Kind.VILLAGER_KILL, "Judgeman reads the villager kill as the charge");
        h.assertTrue(Court.verdict(rec, Court.SILENT, Court.RECORD) == Verdict.CONFISCATION, "one villager killed: Confiscation");
        h.assertTrue(Court.verdict(rec, Court.DENY, Court.MAXIMUM) == Verdict.CONFISCATION, "denying it against the record does not help");
        h.assertTrue(Court.verdict(rec, Court.CONFESS, Court.LENIENCY) == Verdict.NOT_GUILTY, "a confession and leniency: Not Guilty");
        // a clean record is never guilty, whatever is answered
        for (int a = 0; a <= Court.SILENT; a++)
            h.assertTrue(Court.verdict(ActionLog.recent(clean), a, Court.MAXIMUM) == Verdict.NOT_GUILTY, "a clean record: Not Guilty (answer " + a + ")");
        // two players murdered (unprovoked): Death Penalty; provoked, and justified: the score halves
        ActionLog.record(murderer, ActionLog.Kind.PLAYER_KILL, 1f, false, "victim a");
        ActionLog.record(murderer, ActionLog.Kind.PLAYER_KILL, 1f, false, "victim b");
        h.assertTrue(Court.verdict(ActionLog.recent(murderer), Court.SILENT, Court.RECORD) == Verdict.DEATH_PENALTY, "two players murdered: Death Penalty");
        log.clear(murderer.getUUID());
        ActionLog.record(murderer, ActionLog.Kind.PLAYER_KILL, 1f, true, "attacker");
        h.assertTrue(Court.judge(ActionLog.recent(murderer), Court.JUSTIFY, Court.RECORD) == 3f, "a provoked kill, justified: 6 x 0.5 = 3 (Not Guilty)");
        for (ServerPlayer p : List.of(killer, clean, murderer)) log.clear(p.getUUID());
        h.succeed();
    }

    /** The trial run end to end on a stand-in domain: read, answers, verdict on the impact, Confiscation sealing the moves. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void trialConfiscates(GameTestHelper h) {
        ServerPlayer judge = CastTests.sorcerer(h, "deadly_sentencing", 4);
        ServerPlayer defendant = CastTests.sorcerer(h, "straw_doll", 2);
        ActionLog log = ActionLog.get(h.getLevel().getServer());
        log.clear(defendant.getUUID());
        ActionLog.record(defendant, ActionLog.Kind.VILLAGER_KILL, 1f, false, "a villager");
        long now = h.getLevel().getGameTime();
        DomainContentTests.View v = new DomainContentTests.View(DomainContentTests.def(h, "deadly_sentencing"), judge, h.getLevel(),
                h.absoluteVec(new Vec3(4.5, 1, 4.5)), 16, now, now + 600);
        v.occ.add(defendant);
        h.assertTrue(v.sureHit() instanceof Trial, "the trial sure-hit must be registered");
        v.sureHit().start(v, v.params());
        Trial.Session s = Trial.sessionFor(v);
        h.assertTrue(s != null && s.defendant == defendant, "the occupant with a record is the defendant");
        h.assertTrue(s.charge != null && s.charge.kind() == ActionLog.Kind.VILLAGER_KILL, "the charge is read from the record");
        h.assertTrue(CastPipeline.press(defendant, "z", false, new Vec3(0, 0, 1), -1) == Reject.STATE, "no technique in session");
        float hp = defendant.getHealth();
        defendant.hurt(h.getLevel().damageSources().playerAttack(judge), 4f);
        h.assertTrue(defendant.getHealth() == hp, "no violence until the verdict");
        int[] t = {0};
        h.onEachTick(() -> {
            if (Trial.sessionFor(v) != null) v.sureHit().tick(v, v.params());
            t[0]++;
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(s.phase == Trial.ANSWER, "after the reading the court waits for answers, phase " + s.phase);
            answer(s, defendant, Court.SILENT);
            answer(s, judge, Court.RECORD);
        });
        h.runAtTickTime(250, () -> {
            h.assertTrue(s.phase == Trial.DONE, "the verdict has landed, phase " + s.phase);
            h.assertTrue(s.verdict == Verdict.CONFISCATION, "a villager kill: Confiscation, got " + s.verdict);
            SorcererData d = defendant.getData(ModAttachments.SORCERER);
            h.assertTrue(d.sealedUntil > h.getLevel().getGameTime(), "Confiscation seals the defendant's technique");
            Reject r = CastPipeline.press(defendant, "z", false, new Vec3(0, 0, 1), -1);
            h.assertTrue(r == Reject.LOCKED, "a confiscated technique cannot be cast, got " + r);
            v.sureHit().stop(v, v.params());
            h.assertTrue(Trial.sessionFor(v) == null, "stop ends the court");
            d.sealedUntil = 0;
            defendant.getPersistentData().remove("jjkcraft_confiscated_since");
            log.clear(defendant.getUUID());
            CastPipeline.reset(defendant);
            com.tylermessick.jjkcraft.core.TechniqueHolders.get(defendant.server).release(defendant.getUUID());
            CastTests.done(h, judge);
        });
    }

    static void answer(Trial.Session s, ServerPlayer p, int a) {
        Trial.answer(p, a);
    }

    static boolean alive(LivingEntity e) {
        return e.isAlive();
    }

    static Sanctions.Conviction conviction(ServerPlayer p) {
        return Sanctions.conviction(p);
    }
}
