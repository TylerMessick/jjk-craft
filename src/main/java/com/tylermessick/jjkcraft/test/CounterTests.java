package com.tylermessick.jjkcraft.test;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.Awakening;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.domain.CounterSystem;
import com.tylermessick.jjkcraft.domain.Counters;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.limitless.InfinitySystem;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M3 acceptance for the counters (Build spec section 5 and 10): Simple Domain, Heavenly Restriction and Domain
 * Amplification keep a sure-hit off their bearer, run through a stub domain the way the domain core runs its
 * occupants (Counters.blocksSureHit gates SureHit.apply), and through Hit for sure-hit strikes; Simple Domain drains
 * 8 CE/s, caps movement at 0.05 b/t, blocks technique moves and strikes arrows away; Amplification nullifies
 * technique hits and pushes and lets its user's blows through Infinity.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CounterTests {
    private CounterTests() {}

    private static final Vec3 LOOK = new Vec3(0, 0, 1);

    /** A sure-hit that records who it landed on. */
    static final class RecordingSureHit implements SureHit {
        final List<LivingEntity> hit = new ArrayList<>();

        @Override
        public void apply(DomainView d, LivingEntity occupant, Map<String, JsonElement> params) {
            hit.add(occupant);
            // no attacker entity: a hit "caused by" the golem would be scaled to 0 by the test server's difficulty
            Hit.strike(null, null, occupant, 4f, List.of(Hit.SURE_HIT, Hit.RAW));
        }
    }

    /** The smallest DomainView: an owner, a centre, the occupants. */
    record StubDomain(LivingEntity owner, ServerLevel level, Vec3 center, List<LivingEntity> occupants) implements DomainView {
        @Override public DomainDef def() { return null; }
        @Override public float radius() { return 16; }
        @Override public long startTick() { return 0; }
        @Override public long endTick() { return Long.MAX_VALUE; }
    }

    /** One sure-hit beat as the domain core runs it: every occupant without a counter gets apply(). */
    static void beat(StubDomain d, SureHit s) {
        for (LivingEntity o : d.occupants()) if (!Counters.blocksSureHit(o, d.owner())) s.apply(d, o, Map.of());
    }

    static IronGolem owner(GameTestHelper h) {
        IronGolem g = h.spawn(EntityType.IRON_GOLEM, new Vec3(0.5, 1, 0.5));
        g.setNoAi(true);
        return g;
    }

    /** Switches everything off, frees the players' techniques, and passes the test once. */
    static void finish(GameTestHelper h, ServerPlayer... ps) {
        for (ServerPlayer p : ps) {
            CounterSystem.stopAll(p, "test end");
            com.tylermessick.jjkcraft.move.CastPipeline.reset(p);
            com.tylermessick.jjkcraft.core.TechniqueHolders.get(p.server).release(p.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void simpleDomainBlocksSureHit(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 1);
        ServerPlayer bare = CastTests.sorcerer(h, "ten_shadows", 1);
        bare.setPos(h.absoluteVec(new Vec3(4.5, 1, 4.5)));
        // an occupant with no counter at all, to see the sure-hit land
        net.minecraft.world.entity.animal.Cow cow = h.spawn(EntityType.COW, new Vec3(3.5, 1, 0.5));
        cow.setNoAi(true);
        IronGolem owner = owner(h);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        h.assertTrue(CounterSystem.toggleSimpleDomain(p) == Reject.NONE, "Simple Domain must switch on at Grade 3");
        h.assertTrue(d.simpleDomainOn, "simpleDomainOn must be set");
        h.assertTrue(Counters.blocksSureHit(p, owner), "Simple Domain must block the sure-hit");
        h.assertFalse(Counters.blocksSureHit(bare, owner), "a sorcerer without a counter is hit");

        StubDomain dom = new StubDomain(owner, h.getLevel(), owner.position(), List.of(p, bare, cow));
        RecordingSureHit s = new RecordingSureHit();
        float hp = p.getHealth(), cowHp = cow.getHealth();
        beat(dom, s);
        h.assertTrue(!s.hit.contains(p) && s.hit.contains(bare) && s.hit.contains(cow),
                "the stub domain's sure-hit must skip the Simple Domain user only, hit " + s.hit);
        h.assertTrue(p.getHealth() == hp, "the Simple Domain user must take no sure-hit damage");
        h.assertTrue(cow.getHealth() < cowHp, "an occupant without a counter takes the sure-hit");
        // a sure-hit strike that reaches Hit directly is stopped there too
        h.assertTrue(Hit.strike(owner, null, p, 4f, List.of(Hit.SURE_HIT, Hit.RAW)) == 0f, "Hit must refuse a sure-hit on a Simple Domain user");

        h.assertTrue(CounterSystem.toggleSimpleDomain(p) == Reject.NONE, "a second press switches it off");
        h.assertFalse(d.simpleDomainOn, "simpleDomainOn must clear");
        h.assertFalse(Counters.blocksSureHit(p, owner), "with Simple Domain off the sure-hit lands again");
        owner.discard();
        cow.discard();
        finish(h, p, bare);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void hrImmune(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 5);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.origin = Origin.HEAVENLY_RESTRICTION;
        d.ce = 0;
        IronGolem owner = owner(h);
        h.assertTrue(Counters.blocksSureHit(p, owner), "Heavenly Restriction: the sure-hit cannot lock on");
        RecordingSureHit s = new RecordingSureHit();
        beat(new StubDomain(owner, h.getLevel(), owner.position(), List.of(p)), s);
        h.assertTrue(s.hit.isEmpty(), "the stub domain must skip a Heavenly Restriction occupant");
        // no CE: neither counter switches on
        h.assertTrue(CounterSystem.toggleSimpleDomain(p) == Reject.NOT_OWNED, "Heavenly Restriction has no Simple Domain");
        h.assertTrue(CounterSystem.toggleAmplification(p) == Reject.NOT_OWNED, "Heavenly Restriction has no Amplification");
        owner.discard();
        finish(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void amplificationBlocksSureHit(GameTestHelper h) {
        ServerPlayer low = CastTests.sorcerer(h, "limitless", 3);
        h.assertTrue(CounterSystem.toggleAmplification(low) == Reject.LOCKED, "Amplification unlocks at Grade 1, not Semi-1");
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 4);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        IronGolem owner = owner(h);
        h.assertTrue(CounterSystem.toggleAmplification(p) == Reject.NONE, "Amplification must switch on at Grade 1");
        h.assertTrue(d.amplificationOn, "amplificationOn must be set");
        h.assertTrue(Counters.blocksSureHit(p, owner), "Amplification must block the sure-hit");
        RecordingSureHit s = new RecordingSureHit();
        beat(new StubDomain(owner, h.getLevel(), owner.position(), List.of(p)), s);
        h.assertTrue(s.hit.isEmpty(), "the stub domain must skip an amplified occupant");
        float hp = p.getHealth();
        h.assertTrue(Hit.strike(owner, null, p, 4f, List.of(Hit.SURE_HIT, Hit.RAW)) == 0f, "Hit must nullify a sure-hit on Amplification");
        // any technique touching the body is nullified: a Blue hit, a push
        var blue = Moves.get(p.registryAccess(), "blue").orElse(null);
        h.assertTrue(Hit.strike(owner, blue, p, 6f, List.of(Hit.PROJECTILE)) == 0f, "a technique projectile must be nullified");
        Vec3 v0 = p.getDeltaMovement();
        Fx.knock(p, new Vec3(1, 0, 0), 2.0);
        h.assertTrue(p.getDeltaMovement().equals(v0), "a technique push must be nullified");
        h.assertTrue(p.getHealth() == hp, "no technique damage may land on Amplification");
        // the user's own technique is off
        h.assertTrue(CastPipeline.press(p, "x", false, LOOK, -1) == Reject.STATE, "technique moves are refused under Amplification");
        // switching Simple Domain on switches Amplification off (they are exclusive)
        h.assertTrue(CounterSystem.toggleSimpleDomain(p) == Reject.NONE, "Simple Domain switches on over Amplification");
        h.assertTrue(d.simpleDomainOn && !d.amplificationOn, "the two counters are exclusive");
        owner.discard();
        finish(h, p, low);
    }

    /** An amplified fist goes through Infinity (the Infinity holder here is a golem; the rule is the attacker's). */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void amplificationPiercesInfinity(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "ten_shadows", 4);
        IronGolem g = owner(h);
        InfinitySystem.enable(g, 1f, 0.55f, 0.3f, 3f, 100, List.of("amplification", "sure_hit", "inverted_spear", "black_flash", "soul"));
        float before = g.getHealth();
        g.invulnerableTime = 0;
        g.hurt(p.damageSources().playerAttack(p), 5f);
        h.assertTrue(g.getHealth() == before, "Infinity must stop a plain blow");
        h.assertTrue(CounterSystem.toggleAmplification(p) == Reject.NONE, "Amplification on");
        g.invulnerableTime = 0;
        g.hurt(p.damageSources().playerAttack(p), 5f);
        h.assertTrue(g.getHealth() < before, "an amplified blow must land through Infinity");
        InfinitySystem.disable(g);
        g.discard();
        finish(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void simpleDomainDrainAndSpeedCap(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 2);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        double free = CounterSystem.groundSpeed(p);
        p.setSprinting(true);
        h.assertTrue(CounterSystem.toggleSimpleDomain(p) == Reject.NONE, "Simple Domain on");
        h.assertFalse(p.isSprinting(), "Simple Domain stops sprinting");
        h.assertTrue(CounterSystem.groundSpeed(p) <= 0.0501, "ground speed must be capped at 0.05 b/t, got " + CounterSystem.groundSpeed(p));
        h.assertTrue(CastPipeline.press(p, "x", false, LOOK, -1) == Reject.STATE, "technique moves are refused under Simple Domain");
        float ce0 = d.ce;
        long t0 = h.getTick();
        h.runAtTickTime(t0 + 20, () -> {
            float spent = ce0 - d.ce;
            h.assertTrue(spent > 7.0f && spent < 9.0f, "Simple Domain drains 8 CE a second, spent " + spent + " in 20 ticks");
            h.assertTrue(CounterSystem.groundSpeed(p) <= 0.0501, "the cap holds");
            d.ce = 0.3f; // less than one tick's drain: it ends on the next tick
        });
        h.runAtTickTime(t0 + 23, () -> {
            h.assertFalse(d.simpleDomainOn, "Simple Domain ends at 0 CE");
            h.assertTrue(Math.abs(CounterSystem.groundSpeed(p) - free) < 1e-6, "speed comes back when it ends, " + CounterSystem.groundSpeed(p) + " vs " + free);
            finish(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void simpleDomainStrikesArrowAway(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 2);
        p.setPos(h.absoluteVec(new Vec3(2.5, 11, 2.5)));
        p.setNoGravity(true);
        h.assertTrue(CounterSystem.toggleSimpleDomain(p) == Reject.NONE, "Simple Domain on");
        float hp = p.getHealth();
        Arrow arrow = new Arrow(EntityType.ARROW, h.getLevel());
        arrow.setPos(p.position().add(0, 1.2, -6));
        arrow.setDeltaMovement(0, 0, 1.2);
        arrow.setNoGravity(true);
        h.getLevel().addFreshEntity(arrow);
        h.runAtTickTime(h.getTick() + 12, () -> {
            h.assertTrue(arrow.getTags().contains("jjkcraft.sd_deflected"), "the arrow must be struck away at the field's edge");
            h.assertTrue(arrow.getDeltaMovement().z < 0, "the struck arrow flies back out, vz " + arrow.getDeltaMovement().z);
            h.assertTrue(p.getHealth() == hp, "the arrow must not land, hp " + p.getHealth());
            arrow.discard();
            finish(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void countersStopOnTechniqueChange(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 4);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        h.assertTrue(CounterSystem.toggleAmplification(p) == Reject.NONE, "Amplification on");
        long t0 = h.getTick();
        h.runAtTickTime(t0 + 2, () -> Awakening.setTechnique(p, d, JjkCraft.id("straw_doll")));
        h.runAtTickTime(t0 + 5, () -> {
            h.assertFalse(d.amplificationOn, "a technique change must switch Amplification off");
            h.assertFalse(Counters.nullifies(p), "nothing is nullified any more");
            finish(h, p);
        });
    }
}
